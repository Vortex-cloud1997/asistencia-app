package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.ManageEmployeesUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.List;

@ApplicationScoped
public class ManageEmployeesService implements ManageEmployeesUseCase {

    private final EmployeeRepository empleados;
    private final EmployeeSessionRepository sesiones;
    private final SecretProtector secretos;
    private final Clock reloj;

    public ManageEmployeesService(EmployeeRepository empleados, EmployeeSessionRepository sesiones,
                                  SecretProtector secretos, Clock reloj) {
        this.empleados = empleados;
        this.sesiones = sesiones;
        this.secretos = secretos;
        this.reloj = reloj;
    }

    @Override
    public List<EmployeeSummary> listar(Long companyId) {
        return empleados.deEmpresa(companyId).stream()
                .map(e -> new EmployeeSummary(e.id(), e.codigo(), e.nombre(), e.cargo(), e.activo(), e.pinTemporal()))
                .toList();
    }

    @Override
    @Transactional
    public CreatedEmployee crear(Long companyId, String codigo, String nombre, String cargo) {
        String pin = secretos.nuevoPinTemporal();
        Employee nuevo = Employee.nuevo(companyId, codigo, nombre, cargo, secretos.hashPin(pin));
        if (empleados.porCodigo(companyId, nuevo.codigo()).isPresent()) {
            throw new AttendanceException(Reason.CODIGO_YA_REGISTRADO);
        }
        Employee creado = empleados.guardar(nuevo);
        return new CreatedEmployee(creado.id(), creado.codigo(), creado.nombre(), pin);
    }

    @Override
    @Transactional
    public TemporaryPin restablecerPin(Long companyId, Long employeeId) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        String pin = secretos.nuevoPinTemporal();
        empleados.guardar(empleado.conPinTemporal(secretos.hashPin(pin)));
        // Quien conocía el PIN anterior pierde el acceso en su celular
        sesiones.revokeActive(empleado.id(), reloj.instant(), RevokeReason.PIN_CHANGED);
        return new TemporaryPin(pin);
    }

    @Override
    @Transactional
    public void desactivar(Long companyId, Long employeeId) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        empleados.guardar(empleado.desactivado());
        sesiones.revokeActive(empleado.id(), reloj.instant(), RevokeReason.ADMIN);
    }

    @Override
    @Transactional
    public void reactivar(Long companyId, Long employeeId) {
        empleados.guardar(deLaEmpresa(companyId, employeeId).reactivado());
    }

    /** Bloquea la fila: un cambio de PIN no se cruza con una marcación en curso del mismo empleado. */
    private Employee deLaEmpresa(Long companyId, Long employeeId) {
        return empleados.porIdParaMarcar(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new AttendanceException(Reason.EMPLEADO_NO_ENCONTRADO));
    }
}
