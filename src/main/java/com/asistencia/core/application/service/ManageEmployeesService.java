package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.ManageEmployeesUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.List;

@ApplicationScoped
public class ManageEmployeesService implements ManageEmployeesUseCase {

    private final EmployeeRepository empleados;
    private final OfficeSiteRepository sedes;
    private final EmployeeSessionRepository sesiones;
    private final SecretProtector secretos;
    private final Clock reloj;

    public ManageEmployeesService(EmployeeRepository empleados, EmployeeSessionRepository sesiones,
                                  SecretProtector secretos, OfficeSiteRepository sedes, Clock reloj) {
        this.empleados = empleados;
        this.sedes = sedes;
        this.sesiones = sesiones;
        this.secretos = secretos;
        this.reloj = reloj;
    }

    @Override
    public List<EmployeeSummary> listar(Long companyId) {
        return empleados.deEmpresa(companyId).stream()
                .map(e -> new EmployeeSummary(e.id(), e.codigo(), e.nombre(), e.cargo(), e.activo(), e.pinTemporal(),
                        e.siteId()))
                .toList();
    }

    @Override
    @Transactional
    public CreatedEmployee crear(Long companyId, Long siteId, String codigo, String nombre, String cargo) {
        String pin = secretos.nuevoPinTemporal();
        OfficeSite sede = (siteId == null ? sedes.principalDe(companyId) : sedes.deLaEmpresa(companyId, siteId))
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
        if (!sede.activa()) {
            throw new DomainException(CoreError.SEDE_INACTIVA);
        }
        Employee nuevo = Employee.nuevo(companyId, sede.id(), codigo, nombre, cargo, secretos.hashPin(pin));
        if (empleados.porCodigo(companyId, nuevo.codigo()).isPresent()) {
            throw new DomainException(CoreError.CODIGO_YA_REGISTRADO);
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
    @Override
    @Transactional
    public void cambiarSede(Long companyId, Long employeeId, Long siteId) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        boolean activa = siteId != null && sedes.deLaEmpresa(companyId, siteId)
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA)).activa();
        if (!activa) {
            throw new DomainException(CoreError.SEDE_INACTIVA);
        }
        empleados.guardar(empleado.enSede(siteId));
    }

    private Employee deLaEmpresa(Long companyId, Long employeeId) {
        return empleados.porIdParaMarcar(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
    }
}
