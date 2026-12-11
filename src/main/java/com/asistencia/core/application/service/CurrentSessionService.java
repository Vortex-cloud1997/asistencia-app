package com.asistencia.core.application.service;

import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.in.CurrentSessionUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;

@ApplicationScoped
public class CurrentSessionService implements CurrentSessionUseCase {

    private final EmployeeSessionRepository sesiones;
    private final EmployeeRepository empleados;
    private final CompanyRepository companies;
    private final SecretProtector secretos;
    private final SessionRules reglas;
    private final Clock reloj;

    public CurrentSessionService(EmployeeSessionRepository sesiones, EmployeeRepository empleados,
                                 CompanyRepository companies, SecretProtector secretos,
                                 SessionRules reglas, Clock reloj) {
        this.sesiones = sesiones;
        this.empleados = empleados;
        this.companies = companies;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Override
    public SessionProfile current(String tokenSesion) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new AttendanceException(Reason.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new AttendanceException(Reason.SESION_INVALIDA));
        sesion.ensureUsable(reloj.instant(), reglas.inactividad());

        Employee empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new AttendanceException(Reason.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        Company company = companies.byId(empleado.companyId())
                .orElseThrow(() -> new AttendanceException(Reason.SESION_INVALIDA));
        return new SessionProfile(empleado, CompanyBrandingService.toBranding(company));
    }
}
