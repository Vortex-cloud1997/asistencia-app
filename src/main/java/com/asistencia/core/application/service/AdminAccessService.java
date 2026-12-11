package com.asistencia.core.application.service;

import com.asistencia.core.application.AdminRules;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.in.AdminAccessUseCase;
import com.asistencia.core.application.port.out.AccessLinkRepository;
import com.asistencia.core.application.port.out.AdministratorRepository;
import com.asistencia.core.application.port.out.AdministratorSessionRepository;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.LoginFailureRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import com.asistencia.core.domain.model.AccessLink;
import com.asistencia.core.domain.model.Administrator;
import com.asistencia.core.domain.model.AdministratorSession;
import com.asistencia.core.domain.model.AdministratorSession.RevokeReason;
import com.asistencia.core.domain.model.Company;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class AdminAccessService implements AdminAccessUseCase {

    /** Los intentos fallidos del panel comparten tabla con los del celular; ninguna empresa usa «@». */
    static final String CUENTA_PANEL = "@admin";

    private final AdministratorRepository administradoras;
    private final AdministratorSessionRepository sesiones;
    private final AccessLinkRepository enlaces;
    private final CompanyRepository companies;
    private final LoginFailureRepository fallos;
    private final SecretProtector secretos;
    private final AdminRules reglas;
    private final SessionRules reglasIntentos;
    private final Clock reloj;

    public AdminAccessService(AdministratorRepository administradoras, AdministratorSessionRepository sesiones,
                              AccessLinkRepository enlaces, CompanyRepository companies,
                              LoginFailureRepository fallos, SecretProtector secretos, AdminRules reglas,
                              SessionRules reglasIntentos, Clock reloj) {
        this.administradoras = administradoras;
        this.sesiones = sesiones;
        this.enlaces = enlaces;
        this.companies = companies;
        this.fallos = fallos;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reglasIntentos = reglasIntentos;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void activar(String tokenEnlace, String contrasena) {
        Administrator.exigirContrasenaValida(contrasena);   // antes de gastar el enlace
        Instant ahora = reloj.instant();
        AccessLink enlace = Optional.ofNullable(tokenEnlace)
                .flatMap(token -> enlaces.porHuellaParaUsar(secretos.huellaDeLlave(token)))
                .orElseThrow(() -> new AttendanceException(Reason.ENLACE_NO_VALIDO));
        enlace.usar(ahora);
        enlaces.guardar(enlace);

        Administrator administradora = administradoras.porId(enlace.administratorId())
                .filter(Administrator::activa)
                .orElseThrow(() -> new AttendanceException(Reason.ENLACE_NO_VALIDO));
        administradora.definirContrasena(secretos.hashContrasena(contrasena));
        administradoras.guardar(administradora);
        // Si alguien conocía la contraseña anterior, pierde el acceso
        sesiones.revocarActivas(administradora.id(), ahora, RevokeReason.PASSWORD_RESET);
    }

    @Override
    @Transactional(dontRollbackOn = AttendanceException.class)   // el intento fallido debe quedar registrado
    public String ingresar(String correo, String contrasena, String ip) {
        Instant ahora = reloj.instant();
        String cuenta = Administrator.normalizarCorreo(correo);
        Instant desde = ahora.minus(reglasIntentos.ventanaIntentos());
        if (fallos.countForAccountSince(CUENTA_PANEL, cuenta, desde) >= reglasIntentos.maxFallosCuenta()
                || fallos.countForIpSince(ip, desde) >= reglasIntentos.maxFallosIp()) {
            throw new AttendanceException(Reason.DEMASIADOS_INTENTOS);
        }

        // Mismo error en todos los casos para no revelar qué correos existen
        Optional<Administrator> valida = administradoras.porCorreo(cuenta)
                .filter(Administrator::puedeIngresar)
                .filter(a -> empresaActiva(a.companyId()))
                .filter(a -> secretos.contrasenaCoincide(contrasena, a.hashContrasena()));
        if (valida.isEmpty()) {
            fallos.record(CUENTA_PANEL, cuenta, ip, ahora);
            throw new AttendanceException(Reason.ACCESO_INVALIDO);
        }
        String token = secretos.nuevoSecretoAleatorio();
        sesiones.guardar(AdministratorSession.abrir(valida.get().id(), secretos.huellaDeLlave(token), ahora));
        return token;
    }

    @Override
    @Transactional
    public void salir(String tokenSesion) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            return;
        }
        sesiones.porHuella(secretos.huellaDeLlave(tokenSesion)).ifPresent(sesion -> {
            sesion.revocar(reloj.instant(), RevokeReason.LOGOUT);
            sesiones.guardar(sesion);
        });
    }

    @Override
    @Transactional
    public CurrentAdministrator actual(String tokenSesion) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new AttendanceException(Reason.SESION_INVALIDA);
        }
        Instant ahora = reloj.instant();
        AdministratorSession sesion = sesiones.porHuella(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new AttendanceException(Reason.SESION_INVALIDA));
        sesion.exigirUsable(ahora, reglas.inactividad());

        Administrator administradora = administradoras.porId(sesion.administratorId())
                .filter(Administrator::activa)
                .orElseThrow(() -> new AttendanceException(Reason.SESION_REVOCADA));
        Company company = companies.byId(administradora.companyId())
                .filter(Company::active)
                .orElseThrow(() -> new AttendanceException(Reason.SESION_REVOCADA));

        if (sesion.registrarActividad(ahora, reglas.renovarCada())) {
            sesiones.guardar(sesion);
        }
        return new CurrentAdministrator(administradora.id(), company.id(), administradora.nombre(),
                administradora.correo(), administradora.rol(), CompanyBrandingService.toBranding(company));
    }

    private boolean empresaActiva(Long companyId) {
        return companies.byId(companyId).map(Company::active).orElse(false);
    }
}
