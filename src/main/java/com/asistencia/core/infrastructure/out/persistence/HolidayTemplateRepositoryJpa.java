package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.HolidayTemplateRepository;
import com.asistencia.core.domain.model.HolidayTemplate;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class HolidayTemplateRepositoryJpa implements HolidayTemplateRepository,
        PanacheRepository<HolidayTemplateEntity> {

    @Override
    public Optional<HolidayTemplate> delAnio(int anio) {
        List<HolidayTemplate.Entry> entradas = list("anio = ?1 order by fecha", anio).stream()
                .map(e -> new HolidayTemplate.Entry(e.fecha, e.nombre))
                .toList();
        return entradas.isEmpty() ? Optional.empty() : Optional.of(new HolidayTemplate(anio, entradas));
    }

    @Override
    public void reemplazar(HolidayTemplate plantilla) {
        delete("anio", plantilla.anio());
        flush();   // la fecha es única: primero se van las viejas
        for (HolidayTemplate.Entry entrada : plantilla.entradas()) {
            HolidayTemplateEntity e = new HolidayTemplateEntity();
            e.anio = plantilla.anio();
            e.fecha = entrada.fecha();
            e.nombre = entrada.nombre();
            persist(e);
        }
    }
}
