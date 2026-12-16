package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.domain.model.RemoteWorkPeriod;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class RemoteWorkRepositoryJpa implements RemoteWorkRepository, PanacheRepository<RemoteWorkPeriodEntity> {

    @Override
    public List<RemoteWorkPeriod> vigentesYFuturos(Long employeeId, LocalDate hoy) {
        return list("employeeId = ?1 and hasta >= ?2 order by desde", employeeId, hoy).stream()
                .map(RemoteWorkRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public Map<Long, LocalDate> enTeletrabajoHoy(Long companyId, LocalDate hoy) {
        Map<Long, LocalDate> hasta = new HashMap<>();
        list("companyId = ?1 and desde <= ?2 and hasta >= ?2", companyId, hoy)
                .forEach(p -> hasta.merge(p.employeeId, p.hasta, (a, b) -> a.isAfter(b) ? a : b));
        return hasta;
    }

    @Override
    public boolean enTeletrabajo(Long employeeId, LocalDate dia) {
        return count("employeeId = ?1 and desde <= ?2 and hasta >= ?2", employeeId, dia) > 0;
    }

    @Override
    public Optional<RemoteWorkPeriod> deLaEmpresa(Long companyId, Long periodId) {
        return find("id = ?1 and companyId = ?2", periodId, companyId).firstResultOptional()
                .map(RemoteWorkRepositoryJpa::aDominio);
    }

    @Override
    public RemoteWorkPeriod guardar(RemoteWorkPeriod p) {
        RemoteWorkPeriodEntity e = new RemoteWorkPeriodEntity();
        e.companyId = p.companyId();
        e.employeeId = p.employeeId();
        e.desde = p.desde();
        e.hasta = p.hasta();
        e.creadoPor = p.creadoPor();
        e.creadoEn = p.creadoEn();
        persist(e);
        return aDominio(e);
    }

    @Override
    public void borrar(Long periodId) {
        deleteById(periodId);
    }

    private static RemoteWorkPeriod aDominio(RemoteWorkPeriodEntity e) {
        return new RemoteWorkPeriod(e.id, e.companyId, e.employeeId, e.desde, e.hasta, e.creadoPor, e.creadoEn);
    }
}
