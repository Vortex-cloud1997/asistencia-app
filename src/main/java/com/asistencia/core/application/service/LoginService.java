package com.asistencia.core.application.service;

import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.in.LoginUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.LoginFailureRepository;
import com.asistencia.core.application.port.out.MobileDeviceGuard;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class LoginService implements LoginUseCase {

    private final CompanyRepository companies;
    private final EmployeeRepository empleados;
    private final EmployeeSessionRepository sesiones;
    private final LoginFailureRepository fallos;
    private final SecretProtector secretos;
    private final SessionRules reglas;
    private final MobileDeviceGuard celulares;
    private final Clock reloj;

    public LoginService(CompanyRepository companies, EmployeeRepository empleados,
                                 EmployeeSessionRepository sesiones, LoginFailureRepository fallos,
                                 SecretProtector secretos, SessionRules reglas, Clock reloj, MobileDeviceGuard celulares) {
        this.companies = companies;
        this.empleados = empleados;
        this.sesiones = sesiones;
        this.fallos = fallos;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
        this.celulares = celulares;
    }

    /** Llamar al otro método desde aquí no pasa por el interceptor: por eso este también abre la transacción. */
    @Override
    @Transactional(dontRollbackOn = DomainException.class)
    public StartedSession iniciar(String empresa, String codigo, String pin, String ip, Channel canal) {
        return iniciar(empresa, codigo, pin, ip, canal, null);
    }

    @Override
    @Transactional(dontRollbackOn = DomainException.class)   // el intento fallido debe quedar registrado
    public StartedSession iniciar(String empresa, String codigo, String pin, String ip, Channel canal,
                                  String dispositivo) {
        Instant ahora = reloj.instant();
        Instant desde = ahora.minus(reglas.ventanaIntentos());
        if (fallos.countForAccountSince(empresa, codigo, desde) >= reglas.maxFallosCuenta()
                || fallos.countForIpSince(ip, desde) >= reglas.maxFallosIp()) {
            throw new DomainException(CoreError.DEMASIADOS_INTENTOS);
        }

        // Mismo error en todos los casos para no revelar qué empresas o códigos existen.
        Optional<Company> laEmpresa = companies.byCode(empresa)
                .filter(Company::active);
        Optional<Employee> valido = laEmpresa
                .flatMap(company -> empleados.porCodigo(company.id(), codigo))
                .filter(Employee::activo)
                .filter(empleado -> secretos.pinCoincide(pin, empleado.pinHash()));
        if (valido.isEmpty()) {
            fallos.record(empresa, codigo, ip, ahora);
            throw new DomainException(CoreError.CREDENCIALES_INVALIDAS);
        }
        Employee empleado = valido.get();
        // Con el código y el PIN correctos ya se puede decir por qué: la PC es solo para quien marca desde ella
        if (canal == Channel.DESK && !empleado.marcaDesdeSuPc()) {
            throw new DomainException(CoreError.MARCA_CON_TABLET);
        }

        // Mismo bloqueo que al marcar: logins simultáneos del empleado se procesan uno por uno.
        empleados.porIdParaMarcar(empleado.id());
        // El modo puede exigir el celular registrado (antes de tocar las sesiones: si lo rechaza, nada cambia)
        String dispositivoNuevo = canal == Channel.MOBILE
                ? celulares.alIngresar(laEmpresa.get(), empleado, dispositivo, ahora).orElse(null)
                : null;
        sesiones.revokeActive(empleado.id(), canal, ahora, RevokeReason.REPLACED);

        String token = secretos.nuevoSecretoAleatorio();
        sesiones.save(EmployeeSession.open(empleado.companyId(), empleado.id(), canal, secretos.huellaDeLlave(token), ahora));
        return new StartedSession(empleado, token, dispositivoNuevo);
    }
}
