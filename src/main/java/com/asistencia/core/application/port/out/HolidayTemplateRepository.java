package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.HolidayTemplate;

import java.util.Optional;

/** La plantilla global de feriados por año (la mantiene el operador). */
public interface HolidayTemplateRepository {

    Optional<HolidayTemplate> delAnio(int anio);

    /** Borra la del año y guarda esta en su lugar. */
    void reemplazar(HolidayTemplate plantilla);
}
