package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.ManageRemoteWorkUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.RemoteWorkPeriod;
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
public class ManageRemoteWorkService implements ManageRemoteWorkUseCase {

    private final RemoteWorkRepository periodos;
    private final EmployeeRepository empleados;
    private final AttendanceRules reglas;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageRemoteWorkService(RemoteWorkRepository periodos, EmployeeRepository empleados, AttendanceRules reglas,
                                   AuditLog auditoria, Clock reloj) {
        this.periodos = periodos;
        this.empleados = empleados;
        this.reglas = reglas;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public List<RemoteWorkSummary> listar(Long companyId, Long employeeId) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        return periodos.vigentesYFuturos(empleado.id(), hoy()).stream()
                .map(p -> new RemoteWorkSummary(p.id(), p.desde(), p.hasta()))
                .toList();
    }

    @Override
    @Transactional
    public RemoteWorkSummary agregar(Long companyId, Long employeeId, LocalDate desde, LocalDate hasta,
                                     Actor quien, String ip) {
        if (employeeId == null) {
            throw new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO);
        }
        // Con el bloqueo del empleado: dos altas a la vez no pueden cruzarse
        Employee empleado = empleados.porIdParaMarcar(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        Instant ahora = reloj.instant();
        RemoteWorkPeriod nuevo = RemoteWorkPeriod.nuevo(companyId, empleado.id(), desde, hasta, quien.id(), ahora,
                reglas.diaDe(ahora));
        boolean seCruza = periodos.vigentesYFuturos(empleado.id(), nuevo.desde()).stream()
                .anyMatch(p -> p.seCruzaCon(nuevo.desde(), nuevo.hasta()));
        if (seCruza) {
            throw new DomainException(CoreError.TELETRABAJO_SE_CRUZA);
        }
        RemoteWorkPeriod guardado = periodos.guardar(nuevo);
        auditar(companyId, quien, ip, CoreAuditAction.REMOTE_WORK_ADDED, guardado, empleado,
                Change.nuevo(guardado.desde().toString()), Change.nuevo(guardado.hasta().toString()));
        return new RemoteWorkSummary(guardado.id(), guardado.desde(), guardado.hasta());
    }

    @Override
    @Transactional
    public void quitar(Long companyId, Long periodId, Actor quien, String ip) {
        RemoteWorkPeriod periodo = periodos.deLaEmpresa(companyId, periodId)
                .orElseThrow(() -> new DomainException(CoreError.TELETRABAJO_NO_ENCONTRADO));
        Employee empleado = deLaEmpresa(companyId, periodo.employeeId());
        periodos.borrar(periodo.id());
        auditar(companyId, quien, ip, CoreAuditAction.REMOTE_WORK_REMOVED, periodo, empleado,
                Change.quitado(periodo.desde().toString()), Change.quitado(periodo.hasta().toString()));
    }

    private void auditar(Long companyId, Actor quien, String ip, CoreAuditAction accion, RemoteWorkPeriod periodo,
                         Employee empleado, Change desde, Change hasta) {
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("employee", Change.nuevo(empleado.codigo() + " · " + empleado.nombre()));
        cambios.put("from", desde);
        cambios.put("to", hasta);
        auditoria.registrar(AuditEntry.nueva(companyId, quien, accion, periodo.id(), empleado.id(), cambios, ip,
                reloj.instant()));
    }

    private Employee deLaEmpresa(Long companyId, Long employeeId) {
        if (employeeId == null) {
            throw new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO);
        }
        return empleados.porId(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
    }

    private LocalDate hoy() {
        return reglas.diaDe(reloj.instant());
    }
}
