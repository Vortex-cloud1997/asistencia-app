package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.EmploymentPeriod;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

@ApplicationScoped
public class EmploymentPeriodRepositoryJpa implements EmploymentPeriodRepository,
        PanacheRepository<EmploymentPeriodEntity> {

    @Override
    public EmploymentHistory historiaDe(Long employeeId) {
        return new EmploymentHistory(list("employeeId", employeeId).stream()
                .map(EmploymentPeriodRepositoryJpa::aDominio)
                .toList());
    }

    @Override
    public Map<Long, EmploymentHistory> historiasDeEmpresa(Long companyId) {
        return list("companyId", companyId).stream()
                .map(EmploymentPeriodRepositoryJpa::aDominio)
                .collect(Collectors.groupingBy(EmploymentPeriod::employeeId,
                        Collectors.collectingAndThen(Collectors.toList(), EmploymentHistory::new)));
    }

    @Override
    public EmploymentPeriod guardar(EmploymentPeriod periodo, Instant ahora) {
        if (periodo.id() == null) {
            EmploymentPeriodEntity e = new EmploymentPeriodEntity();
            e.companyId = periodo.companyId();
            e.employeeId = periodo.employeeId();
            e.desde = periodo.desde();
            e.hasta = periodo.hasta();
            e.creadoEn = ahora;
            persist(e);
            return aDominio(e);
        }
        EmploymentPeriodEntity e = findById(periodo.id());
        e.desde = periodo.desde();   // corregir la fecha de ingreso
        e.hasta = periodo.hasta();   // cerrar, reabrir o corregir la baja
        return aDominio(e);
    }

    private static EmploymentPeriod aDominio(EmploymentPeriodEntity e) {
        return new EmploymentPeriod(e.id, e.companyId, e.employeeId, e.desde, e.hasta);
    }
}
