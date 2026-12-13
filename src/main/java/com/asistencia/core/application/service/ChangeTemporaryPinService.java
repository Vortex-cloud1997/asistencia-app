package com.asistencia.core.application.service;

import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.in.ChangeTemporaryPinUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;

@ApplicationScoped
public class ChangeTemporaryPinService implements ChangeTemporaryPinUseCase {

    private final EmployeeSessionRepository sesiones;
    private final EmployeeRepository empleados;
    private final SecretProtector secretos;
    private final SessionRules reglas;
    private final Clock reloj;

    public ChangeTemporaryPinService(EmployeeSessionRepository sesiones, EmployeeRepository empleados,
                                     SecretProtector secretos, SessionRules reglas, Clock reloj) {
        this.sesiones = sesiones;
        this.empleados = empleados;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void definir(String tokenSesion, String pinNuevo, Channel canal) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new DomainException(CoreError.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new DomainException(CoreError.SESION_INVALIDA));
        sesion.ensureChannel(canal);
        sesion.ensureUsable(reloj.instant(), reglas.inactividadDe(canal));

        Employee empleado = empleados.porIdParaMarcar(sesion.employeeId())
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        if (!empleado.pinTemporal()) {
            throw new DomainException(CoreError.PIN_YA_DEFINIDO);   // cambiarlo de nuevo: restablecer desde el panel
        }
        Employee.exigirPinValido(pinNuevo);
        if (secretos.pinCoincide(pinNuevo, empleado.pinHash())) {
            throw new DomainException(CoreError.PIN_NO_VALIDO);    // debe ser distinto del temporal
        }
        empleados.guardar(empleado.conPinDefinitivo(secretos.hashPin(pinNuevo)));
    }
}
