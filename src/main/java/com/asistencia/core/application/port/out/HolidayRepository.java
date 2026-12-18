package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.Holiday;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Los feriados de cada empresa. */
public interface HolidayRepository {

    /** Los de ese año, por fecha. */
    List<Holiday> delAnio(Long companyId, int anio);

    /** Los que caen entre esas fechas (incluidas), por fecha. Para el reporte y las ausencias. */
    List<Holiday> entre(Long companyId, LocalDate desde, LocalDate hasta);

    Optional<Holiday> deLaEmpresa(Long companyId, Long holidayId);

    Optional<Holiday> enFecha(Long companyId, LocalDate fecha);

    /** Inserta uno nuevo o guarda el cambio de uno existente. */
    Holiday guardar(Holiday feriado, Instant ahora);

    void borrar(Long holidayId);
}
