package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.ManageLeavesUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.application.port.out.LeaveRequestRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.LeaveRequest.LeaveType;
import com.asistencia.core.domain.model.LeaveRequest;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class ManageLeavesService implements ManageLeavesUseCase {

    private final LeaveRequestRepository permisos;
    private final EmployeeRepository empleados;
    private final EmploymentPeriodRepository periodos;
    private final AttendanceRules reglas;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageLeavesService(LeaveRequestRepository permisos, EmployeeRepository empleados,
                               EmploymentPeriodRepository periodos, AttendanceRules reglas, AuditLog auditoria,
                               Clock reloj) {
        this.permisos = permisos;
        this.empleados = empleados;
        this.periodos = periodos;
        this.reglas = reglas;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public List<LeaveView> listar(Long companyId, Long employeeId) {
        Employee empleado = empleados.porId(employeeId == null ? -1L : employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        LocalDate inicioMesPasado = reglas.diaDe(reloj.instant()).withDayOfMonth(1).minusMonths(1);
        return permisos.delEmpleadoDesde(empleado.id(), inicioMesPasado).stream()
                .map(ManageLeavesService::vista)
                .toList();
    }

    @Override
    @Transactional
    public LeaveView registrar(Long companyId, Long employeeId, LeaveType tipo, LocalDate desde, LocalDate hasta,
                               String observacion, Actor quien, String ip) {
        // Con el empleado bloqueado: dos permisos a la vez no pueden cruzarse
        Employee empleado = empleados.porIdParaMarcar(employeeId == null ? -1L : employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        Instant ahora = reloj.instant();
        LeaveRequest nuevo = LeaveRequest.aprobadoDesdePanel(companyId, empleado.id(), tipo, desde, hasta, observacion,
                quien.id(), ahora);
        if (!periodos.historiaDe(empleado.id()).trabajoEntre(nuevo.desde(), nuevo.hasta())) {
            throw new DomainException(CoreError.PERMISO_FUERA_DEL_EMPLEO);
        }
        boolean seCruza = permisos.delEmpleadoDesde(empleado.id(), nuevo.desde()).stream()
                .anyMatch(nuevo::seCruzaCon);
        if (seCruza) {
            throw new DomainException(CoreError.PERMISO_SE_CRUZA);
        }
        LeaveRequest guardado = permisos.guardar(nuevo);
        auditar(companyId, quien, ip, CoreAuditAction.LEAVE_CREATED, guardado, empleado, false);
        return vista(guardado);
    }

    @Override
    @Transactional
    public void anular(Long companyId, Long leaveId, Actor quien, String ip) {
        LeaveRequest permiso = permisos.deLaEmpresa(companyId, leaveId == null ? -1L : leaveId)
                .orElseThrow(() -> new DomainException(CoreError.PERMISO_NO_ENCONTRADO));
        Employee empleado = empleados.porIdParaMarcar(permiso.employeeId())
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        LeaveRequest anulado = permisos.guardar(permiso.anulado(quien.id(), reloj.instant()));
        auditar(companyId, quien, ip, CoreAuditAction.LEAVE_CANCELLED, anulado, empleado, true);
    }

    /** Tipo y fechas; la observación nunca (puede traer datos de salud). */
    private void auditar(Long companyId, Actor quien, String ip, CoreAuditAction accion, LeaveRequest permiso,
                         Employee empleado, boolean quitado) {
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("employee", Change.nuevo(empleado.codigo() + " · " + empleado.nombre()));
        cambios.put("leaveType", Change.nuevo(permiso.tipo().name()));
        cambios.put("from", quitado ? Change.quitado(permiso.desde().toString()) : Change.nuevo(permiso.desde().toString()));
        cambios.put("to", quitado ? Change.quitado(permiso.hasta().toString()) : Change.nuevo(permiso.hasta().toString()));
        auditoria.registrar(AuditEntry.nueva(companyId, quien, accion, permiso.id(), empleado.id(), cambios, ip,
                reloj.instant()));
    }

    private static LeaveView vista(LeaveRequest p) {
        return new LeaveView(p.id(), p.tipo(), p.desde(), p.hasta(), p.estado(), p.observacion());
    }
}
