package com.asistencia.mode.desk.application.service;

import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.mode.desk.application.port.in.ManageMobileDevicesUseCase;
import com.asistencia.mode.desk.application.port.out.MobileDeviceRepository;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class ManageMobileDevicesService implements ManageMobileDevicesUseCase {

    private final MobileDeviceRepository celulares;
    private final EmployeeRepository empleados;
    private final EmployeeSessionRepository sesiones;
    private final Clock reloj;

    public ManageMobileDevicesService(MobileDeviceRepository celulares, EmployeeRepository empleados,
                                      EmployeeSessionRepository sesiones, Clock reloj) {
        this.celulares = celulares;
        this.empleados = empleados;
        this.sesiones = sesiones;
        this.reloj = reloj;
    }

    @Override
    public List<RegisteredDevice> registrados(Long companyId) {
        return celulares.activeOfCompany(companyId).stream()
                .map(celular -> new RegisteredDevice(celular.employeeId(), celular.registeredAt()))
                .toList();
    }

    @Override
    @Transactional
    public boolean liberar(Long companyId, Long employeeId) {
        // Con el mismo bloqueo que el ingreso: no se cruza con un ingreso que esté registrando un celular
        Employee empleado = empleados.porIdParaMarcar(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        Instant ahora = reloj.instant();
        boolean tenia = celulares.revokeActive(empleado.id(), ahora);
        // El celular anterior (quizá perdido o robado) deja de poder marcar ya
        sesiones.revokeActive(empleado.id(), Channel.MOBILE, ahora, RevokeReason.ADMIN);
        return tenia;
    }
}
