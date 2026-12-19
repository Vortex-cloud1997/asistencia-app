package com.asistencia.mode.desk.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.CompanyRulesProvider;
import com.asistencia.core.application.PrivacyNoticeProvider;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.QrTokenRepository;
import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.CompanyRules;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.OutOfZonePolicy;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchLocation;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.QrToken;
import com.asistencia.core.domain.service.SiteLocator.Placement;
import com.asistencia.core.domain.service.SiteLocator;
import com.asistencia.mode.desk.application.port.in.RecordDeskPunchUseCase;
import com.asistencia.mode.desk.application.port.out.MobileDeviceRepository;
import com.asistencia.mode.desk.domain.error.DeskError;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Modo escritorio: el celular registrado escanea el QR de la PC del mismo empleado.
 * Cualquier rechazo deshace la transacción: el token no se gasta y se puede volver a escanear.
 */
@ApplicationScoped
public class RecordDeskPunchService implements RecordDeskPunchUseCase {

    private final EmployeeSessionRepository sesiones;
    private final EmployeeRepository empleados;
    private final CompanyRepository companies;
    private final OfficeSiteRepository sedes;
    private final RemoteWorkRepository teletrabajo;
    private final MobileDeviceRepository celulares;
    private final QrTokenRepository tokens;
    private final PunchRepository marcaciones;
    private final SecretProtector secretos;
    private final AttendanceRules reglas;
    private final SessionRules reglasSesion;
    private final CompanyRulesProvider reglasEmpresa;
    private final PrivacyNoticeProvider avisosPrivacidad;
    private final Clock reloj;

    public RecordDeskPunchService(EmployeeSessionRepository sesiones, EmployeeRepository empleados,
                                  CompanyRepository companies, OfficeSiteRepository sedes,
                                  RemoteWorkRepository teletrabajo,
                                  MobileDeviceRepository celulares,
                                  QrTokenRepository tokens, PunchRepository marcaciones, SecretProtector secretos,
                                  AttendanceRules reglas, SessionRules reglasSesion, CompanyRulesProvider reglasEmpresa,
                                  PrivacyNoticeProvider avisosPrivacidad,
                                  Clock reloj) {
        this.sesiones = sesiones;
        this.empleados = empleados;
        this.companies = companies;
        this.sedes = sedes;
        this.teletrabajo = teletrabajo;
        this.celulares = celulares;
        this.tokens = tokens;
        this.marcaciones = marcaciones;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reglasSesion = reglasSesion;
        this.reglasEmpresa = reglasEmpresa;
        this.avisosPrivacidad = avisosPrivacidad;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public DeskPunchResult marcar(DeskPunchRequest solicitud) {
        Instant ahora = reloj.instant();

        // 1. La sesión del celular, el empleado activo y con su PIN definitivo
        EmployeeSession sesion = sesionDelCelular(solicitud.tokenSesion(), ahora);
        Employee empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        empleado.exigirPinDefinitivo();

        // 2. La empresa marca en el modo escritorio
        if (!empleado.marcaDesdeSuPc()) {
            throw new DomainException(DeskError.EMPRESA_EN_MODO_TABLET);   // marca con la tablet
        }
        Company empresa = companies.byId(empleado.companyId())
                .orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));

        // 3. Desde su celular registrado
        exigirCelularRegistrado(empleado.id(), solicitud.secretoDispositivo());

        // 3b. Leyó el aviso de privacidad vigente y tocó «Entendido» (antes de usar el token)
        avisosPrivacidad.exigirAceptado(empleado.companyId(), empleado.id());

        // 4. El token existe, es de la empresa y está vivo (se bloquea su fila)
        if (solicitud.token() == null) {
            throw new DomainException(CoreError.TOKEN_NO_EXISTE);
        }
        QrToken token = tokens.porValorParaUsar(solicitud.token())
                .orElseThrow(() -> new DomainException(CoreError.TOKEN_NO_EXISTE));
        token.exigirEmpresa(empresa.id());

        // 5. Lo mostró la PC (sesión DESK vigente) del mismo empleado
        exigirQrDeSuPc(token, empleado, ahora);
        token.usar(ahora);

        // 6. Ubicación: su sede, otra sede (se registra igual) o fuera de zona. La precisión solo se guarda
        Placement lugar = SiteLocator.ubicar(sedes.deEmpresa(empresa.id()), empleado.siteId(),
                solicitud.latitud(), solicitud.longitud(), solicitud.precisionM());
        PunchLocation ubicacion = lugar.ubicacion();
        // En un día de teletrabajo, lejos de las sedes no es «fuera de zona» ni se rechaza: queda «teletrabajo»
        CompanyRules reglasDeLaEmpresa = reglasEmpresa.de(empresa.id());
        boolean desdeCasa = ubicacion.fueraDeZona() && teletrabajo.enTeletrabajo(empleado.id(), reglas.diaDe(ahora));
        if (desdeCasa) {
            ubicacion = ubicacion.enTeletrabajo();
        } else if (ubicacion.fueraDeZona() && reglasDeLaEmpresa.fueraDeZona() == OutOfZonePolicy.RECHAZAR) {
            throw new DomainException(DeskError.FUERA_DE_ZONA);
        }

        // 7. Bloqueo del empleado, intervalo mínimo y ENTRADA o SALIDA (igual que con la tablet)
        empleados.porIdParaMarcar(empleado.id());
        Instant momento = reloj.instant();
        Optional<LastPunch> ultima = marcaciones.ultimaDe(empleado.id());
        ultima.ifPresent(u -> u.exigirIntervalo(momento, reglasDeLaEmpresa.intervaloMinimo()));
        PunchType tipo = ultima.map(u -> u.siguiente(momento, reglasDeLaEmpresa.duracionMaxima()))
                .orElse(PunchType.ENTRADA);

        tokens.guardar(token);
        marcaciones.guardar(Punch.deEscritorio(empresa.id(), empleado.id(), tipo, momento, solicitud.ip(),
                solicitud.foto(), ubicacion, lugar.siteId(), lugar.otraSede(), desdeCasa));
        // Marcar también es actividad del celular
        if (sesion.touch(ahora, reglasSesion.renovarCada())) {
            sesiones.save(sesion);
        }
        return new DeskPunchResult(empleado.nombre(), empleado.iniciales(), empleado.cargo(), tipo, momento,
                ubicacion.fueraDeZona(), ubicacion.distanciaM(), lugar.sede(), lugar.otraSede(), desdeCasa);
    }

    private EmployeeSession sesionDelCelular(String tokenSesion, Instant ahora) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new DomainException(CoreError.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new DomainException(CoreError.SESION_INVALIDA));
        sesion.ensureChannel(Channel.MOBILE);
        sesion.ensureUsable(ahora, reglasSesion.inactividadDe(Channel.MOBILE));
        return sesion;
    }

    private void exigirCelularRegistrado(Long empleadoId, String secreto) {
        boolean esElRegistrado = secreto != null && !secreto.isBlank()
                && celulares.activeFor(empleadoId)
                        .map(celular -> celular.matches(secretos.huellaDeLlave(secreto)))
                        .orElse(false);
        if (!esElRegistrado) {
            throw new DomainException(DeskError.DISPOSITIVO_NO_REGISTRADO);
        }
    }

    private void exigirQrDeSuPc(QrToken token, Employee empleado, Instant ahora) {
        EmployeeSession deLaPc = sesiones.byId(token.sessionId())
                .orElseThrow(() -> new DomainException(CoreError.TOKEN_NO_EXISTE));
        if (deLaPc.channel() != Channel.DESK) {
            throw new DomainException(CoreError.TOKEN_NO_EXISTE);   // el QR de un celular no se escanea con otro celular
        }
        if (!token.empleadoId().equals(empleado.id())) {
            throw new DomainException(DeskError.TOKEN_DE_OTRO_EMPLEADO);
        }
        if (!deLaPc.isUsable(ahora, reglasSesion.inactividadDe(Channel.DESK))) {
            throw new DomainException(CoreError.TOKEN_DE_SESION_CERRADA);
        }
    }
}
