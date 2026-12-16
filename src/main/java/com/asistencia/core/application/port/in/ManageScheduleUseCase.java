package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * El horario de la empresa, por versiones. Una versión rige desde su fecha (hoy o futura, nunca hacia atrás).
 * Las que aún no empiezan se corrigen o se cancelan; las que ya empezaron se reemplazan con otra desde hoy.
 * Solo la ADMIN; cada cambio queda en la bitácora.
 */
public interface ManageScheduleUseCase {

    ScheduleOverview ver(Long companyId);

    /** Si ya hay una versión con esa fecha (hoy o futura), la reemplaza. Sin cambios no se audita. */
    ScheduleView programar(Long companyId, ScheduleRequest horario, Actor quien, String ip);

    /** Solo una versión que todavía no empieza (fecha posterior a hoy). */
    void cancelar(Long companyId, Long scheduleId, Actor quien, String ip);

    /** @param days solo los días que se trabajan */
    record ScheduleRequest(LocalDate from, Integer toleranceMinutes, List<DayHours> days) {
    }

    record DayHours(DayOfWeek day, LocalTime start, LocalTime end) {
    }

    record ScheduleView(Long id, LocalDate from, int toleranceMinutes, List<DayHours> days) {
    }

    /**
     * @param current  la que rige hoy (null si la empresa nunca configuró su horario)
     * @param upcoming las programadas, de la más próxima a la más lejana
     * @param today    el día de hoy en la zona de la empresa (lo mínimo para «desde»)
     */
    record ScheduleOverview(ScheduleView current, List<ScheduleView> upcoming, LocalDate today) {
    }
}
