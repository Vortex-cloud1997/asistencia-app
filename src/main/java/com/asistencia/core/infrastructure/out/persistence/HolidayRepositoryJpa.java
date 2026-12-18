package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.HolidayRepository;
import com.asistencia.core.domain.model.Holiday;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class HolidayRepositoryJpa implements HolidayRepository, PanacheRepository<HolidayEntity> {

    @Override
    public List<Holiday> delAnio(Long companyId, int anio) {
        return entre(companyId, LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31));
    }

    @Override
    public List<Holiday> entre(Long companyId, LocalDate desde, LocalDate hasta) {
        return list("companyId = ?1 and fecha >= ?2 and fecha <= ?3 order by fecha", companyId, desde, hasta).stream()
                .map(HolidayRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public Optional<Holiday> deLaEmpresa(Long companyId, Long holidayId) {
        return find("id = ?1 and companyId = ?2", holidayId, companyId).firstResultOptional()
                .map(HolidayRepositoryJpa::aDominio);
    }

    @Override
    public Optional<Holiday> enFecha(Long companyId, LocalDate fecha) {
        return find("companyId = ?1 and fecha = ?2", companyId, fecha).firstResultOptional()
                .map(HolidayRepositoryJpa::aDominio);
    }

    @Override
    public Holiday guardar(Holiday feriado, Instant ahora) {
        HolidayEntity e;
        if (feriado.id() == null) {
            e = new HolidayEntity();
            e.companyId = feriado.companyId();
            e.creadoEn = ahora;
        } else {
            e = findById(feriado.id());
        }
        e.fecha = feriado.fecha();
        e.nombre = feriado.nombre();
        e.origen = feriado.origen();
        if (feriado.id() == null) {
            persist(e);
        }
        return aDominio(e);
    }

    @Override
    public void borrar(Long holidayId) {
        deleteById(holidayId);
    }

    private static Holiday aDominio(HolidayEntity e) {
        return new Holiday(e.id, e.companyId, e.fecha, e.nombre, e.origen);
    }
}
