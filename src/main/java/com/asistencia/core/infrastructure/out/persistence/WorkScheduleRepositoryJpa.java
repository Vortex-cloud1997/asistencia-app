package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.WorkScheduleRepository;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
import com.asistencia.core.domain.model.WorkSchedule;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class WorkScheduleRepositoryJpa implements WorkScheduleRepository, PanacheRepository<WorkScheduleEntity> {

    private final Clock reloj;

    public WorkScheduleRepositoryJpa(Clock reloj) {
        this.reloj = reloj;
    }

    @Override
    public Optional<WorkSchedule> vigenteEl(Long companyId, LocalDate dia) {
        return find("companyId = ?1 and vigenteDesde <= ?2 order by vigenteDesde desc", companyId, dia)
                .firstResultOptional()
                .map(WorkScheduleRepositoryJpa::aDominio);
    }

    @Override
    public List<WorkSchedule> posterioresA(Long companyId, LocalDate dia) {
        return list("companyId = ?1 and vigenteDesde > ?2 order by vigenteDesde", companyId, dia).stream()
                .map(WorkScheduleRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public Optional<WorkSchedule> conFecha(Long companyId, LocalDate desde) {
        return find("companyId = ?1 and vigenteDesde = ?2", companyId, desde).firstResultOptional()
                .map(WorkScheduleRepositoryJpa::aDominio);
    }

    @Override
    public Optional<WorkSchedule> deLaEmpresa(Long companyId, Long id) {
        return find("id = ?1 and companyId = ?2", id, companyId).firstResultOptional()
                .map(WorkScheduleRepositoryJpa::aDominio);
    }

    @Override
    public void bloquearEmpresa(Long companyId) {
        getEntityManager().find(CompanyEntity.class, companyId, LockModeType.PESSIMISTIC_WRITE);
    }

    @Override
    public WorkSchedule guardar(WorkSchedule horario) {
        WorkScheduleEntity e = find("companyId = ?1 and vigenteDesde = ?2", horario.companyId(), horario.vigenteDesde())
                .firstResultOptional()
                .orElseGet(WorkScheduleEntity::new);
        e.companyId = horario.companyId();
        e.vigenteDesde = horario.vigenteDesde();
        e.toleranciaMin = horario.toleranciaMin();
        e.creadoEn = reloj.instant();
        e.dias.clear();
        horario.dias().forEach((dia, horas) -> {
            ScheduleDayEmbeddable d = new ScheduleDayEmbeddable();
            d.diaSemana = dia.getValue();
            d.entrada = horas.entrada();
            d.salida = horas.salida();
            e.dias.add(d);
        });
        persist(e);
        return aDominio(e);
    }

    @Override
    public void borrar(Long id) {
        deleteById(id);
    }

    private static WorkSchedule aDominio(WorkScheduleEntity e) {
        Map<DayOfWeek, WorkHours> dias = new EnumMap<>(DayOfWeek.class);
        e.dias.forEach(d -> dias.put(DayOfWeek.of(d.diaSemana), new WorkHours(d.entrada, d.salida)));
        return new WorkSchedule(e.id, e.companyId, e.vigenteDesde, e.toleranciaMin, dias);
    }
}
