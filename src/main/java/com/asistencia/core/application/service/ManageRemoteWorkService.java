package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.ManageRemoteWorkUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.RemoteWorkPeriod;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@ApplicationScoped
public class ManageRemoteWorkService implements ManageRemoteWorkUseCase {

    private final RemoteWorkRepository periodos;
    private final EmployeeRepository empleados;
    private final AttendanceRules reglas;
    private final Clock reloj;

    public ManageRemoteWorkService(RemoteWorkRepository periodos, EmployeeRepository empleados, AttendanceRules reglas,
                                   Clock reloj) {
        this.periodos = periodos;
        this.empleados = empleados;
        this.reglas = reglas;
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
                                     Long administradora) {
        if (employeeId == null) {
            throw new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO);
        }
        // Con el bloqueo del empleado: dos altas a la vez no pueden cruzarse
        Employee empleado = empleados.porIdParaMarcar(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        Instant ahora = reloj.instant();
        RemoteWorkPeriod nuevo = RemoteWorkPeriod.nuevo(companyId, empleado.id(), desde, hasta, administradora, ahora,
                reglas.diaDe(ahora));
        boolean seCruza = periodos.vigentesYFuturos(empleado.id(), nuevo.desde()).stream()
                .anyMatch(p -> p.seCruzaCon(nuevo.desde(), nuevo.hasta()));
        if (seCruza) {
            throw new DomainException(CoreError.TELETRABAJO_SE_CRUZA);
        }
        RemoteWorkPeriod guardado = periodos.guardar(nuevo);
        return new RemoteWorkSummary(guardado.id(), guardado.desde(), guardado.hasta());
    }

    @Override
    @Transactional
    public void quitar(Long companyId, Long periodId) {
        RemoteWorkPeriod periodo = periodos.deLaEmpresa(companyId, periodId)
                .orElseThrow(() -> new DomainException(CoreError.TELETRABAJO_NO_ENCONTRADO));
        periodos.borrar(periodo.id());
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
