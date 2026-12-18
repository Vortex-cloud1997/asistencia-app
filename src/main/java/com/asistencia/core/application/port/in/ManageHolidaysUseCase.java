package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.Holiday.Origin;

import java.time.LocalDate;
import java.util.List;

/**
 * Feriados de la empresa de la sesión (los cambia solo la ADMIN). Valen hacia atrás: agregar uno pasado quita las
 * ausencias de ese día. Cada cambio queda en la bitácora.
 */
public interface ManageHolidaysUseCase {

    /** Los del año, por fecha, y si hay plantilla del operador para ese año. */
    HolidayYear delAnio(Long companyId, int anio);

    HolidayView agregar(Long companyId, LocalDate fecha, String nombre, Actor quien, String ip);

    HolidayView cambiar(Long companyId, Long holidayId, LocalDate fecha, String nombre, Actor quien, String ip);

    void quitar(Long companyId, Long holidayId, Actor quien, String ip);

    /**
     * Copia la plantilla del año. Las fechas que la empresa ya tiene no se tocan (ni se duplican): se puede volver a
     * importar después de que el operador corrija la plantilla.
     */
    ImportResult importar(Long companyId, int anio, Actor quien, String ip);

    record HolidayView(Long id, LocalDate date, String name, Origin origin) {
    }

    /** @param templateAvailable true si el operador cargó la plantilla de ese año */
    record HolidayYear(int year, List<HolidayView> holidays, boolean templateAvailable) {
    }

    /** @param added cuántos se agregaron · @param skipped cuántos ya estaban (por fecha) */
    record ImportResult(int added, int skipped) {
    }
}
