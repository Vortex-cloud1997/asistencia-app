package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Un período de teletrabajo de un empleado, ambos días incluidos. Sin motivo: puede ser un dato de salud.
 *
 * @param creadoPor la administradora que lo registró
 */
public record RemoteWorkPeriod(Long id, Long companyId, Long employeeId, LocalDate desde, LocalDate hasta,
                               Long creadoPor, Instant creadoEn) {

    /** Un año como máximo: lo permanente no es teletrabajo por fechas. */
    public static final int DIAS_MAXIMOS = 366;

    /**
     * @param hoy el día de hoy en la zona de la empresa: no se registran períodos que ya terminaron
     */
    public static RemoteWorkPeriod nuevo(Long companyId, Long employeeId, LocalDate desde, LocalDate hasta,
                                         Long creadoPor, Instant ahora, LocalDate hoy) {
        boolean valido = desde != null && hasta != null && !desde.isAfter(hasta) && !hasta.isBefore(hoy)
                && ChronoUnit.DAYS.between(desde, hasta) < DIAS_MAXIMOS;
        if (!valido) {
            throw new DomainException(CoreError.TELETRABAJO_FECHAS_NO_VALIDAS);
        }
        return new RemoteWorkPeriod(null, companyId, employeeId, desde, hasta, creadoPor, ahora);
    }

    public boolean incluye(LocalDate dia) {
        return !dia.isBefore(desde) && !dia.isAfter(hasta);
    }

    public boolean seCruzaCon(LocalDate otroDesde, LocalDate otroHasta) {
        return !otroHasta.isBefore(desde) && !otroDesde.isAfter(hasta);
    }
}
