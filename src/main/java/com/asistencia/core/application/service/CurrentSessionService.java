package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.PrivacyNoticeProvider;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.in.CurrentSessionUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;

@ApplicationScoped
public class CurrentSessionService implements CurrentSessionUseCase {

    private final EmployeeSessionRepository sesiones;
    private final EmployeeRepository empleados;
    private final CompanyRepository companies;
    private final SecretProtector secretos;
    private final SessionRules reglas;
    private final RemoteWorkRepository teletrabajo;
    private final AttendanceRules reglasAsistencia;
    private final PrivacyNoticeProvider avisosPrivacidad;
    private final Clock reloj;

    public CurrentSessionService(EmployeeSessionRepository sesiones, EmployeeRepository empleados,
                                 CompanyRepository companies, SecretProtector secretos,
                                 SessionRules reglas, RemoteWorkRepository teletrabajo,
                                 AttendanceRules reglasAsistencia, PrivacyNoticeProvider avisosPrivacidad,
                                 Clock reloj) {
        this.avisosPrivacidad = avisosPrivacidad;
        this.teletrabajo = teletrabajo;
        this.reglasAsistencia = reglasAsistencia;
        this.sesiones = sesiones;
        this.empleados = empleados;
        this.companies = companies;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Override
    public SessionProfile current(String tokenSesion, Channel canal) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new DomainException(CoreError.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new DomainException(CoreError.SESION_INVALIDA));
        sesion.ensureChannel(canal);
        sesion.ensureUsable(reloj.instant(), reglas.inactividadDe(canal));

        Employee empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        Company company = companies.byId(empleado.companyId())
                .orElseThrow(() -> new DomainException(CoreError.SESION_INVALIDA));
        boolean teletrabajoHoy = teletrabajo.enTeletrabajo(empleado.id(), reglasAsistencia.diaDe(reloj.instant()));
        boolean avisoPendiente = !avisosPrivacidad.aceptado(empleado.companyId(), empleado.id());
        return new SessionProfile(empleado, CompanyBrandingService.toBranding(company), teletrabajoHoy, avisoPendiente);
    }
}
