package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.time.LocalDate;
import java.util.List;

/** Operador: la lista base de feriados nacionales por año, para todas las empresas. */
public interface HolidayTemplateUseCase {

    /** La del año; vacía si no hay. */
    List<TemplateEntry> ver(int anio);

    /** Reemplaza la del año completa (corrige un traslado por decreto sin reinstalar). */
    List<TemplateEntry> reemplazar(int anio, List<TemplateEntry> entradas, Actor quien, String ip);

    record TemplateEntry(LocalDate date, String name) {
    }
}
