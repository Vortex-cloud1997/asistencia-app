package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.DayStatus;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Decide cómo estuvo una persona un día. Es una función pura: recibe los hechos ya buscados (si trabajaba, el horario,
 * si era feriado, si tenía permiso, si marcó) y no toca la base. Las reglas, en este orden:
 *
 * <pre>
 *   no trabajaba en la empresa        → NO_APLICA
 *   sin control de horario            → SIN_CONTROL
 *   día que todavía no llega          → FUTURO
 *   la empresa no tenía horario       → SIN_HORARIO
 *   el horario dice que no se trabaja → NO_LABORABLE
 *   feriado de la empresa             → FERIADO
 *   permiso aprobado                  → JUSTIFICADO
 *   al menos una marcación            → ASISTIO
 *   hoy, antes de su hora de salida   → PENDIENTE
 *   si no                             → AUSENTE
 * </pre>
 */
public final class DayClassifier {

    private final ZoneId zonaHoraria;

    public DayClassifier(ZoneId zonaHoraria) {
        this.zonaHoraria = zonaHoraria;
    }

    /**
     * Lo que se sabe de una persona un día.
     *
     * @param horario      el que regía ese día (null = la empresa no tenía)
     * @param justificado  un permiso APROBADO cubre ese día
     * @param marco        tiene al menos una marcación ese día (entrada o salida)
     */
    public record DayFacts(LocalDate dia, boolean trabajaba, boolean controlHorario, WorkSchedule horario,
                           boolean feriado, boolean justificado, boolean marco) {
    }

    public DayStatus clasificar(DayFacts h, Instant ahora) {
        LocalDate hoy = LocalDate.ofInstant(ahora, zonaHoraria);
        if (!h.trabajaba()) {
            return DayStatus.NO_APLICA;
        }
        if (!h.controlHorario()) {
            return DayStatus.SIN_CONTROL;
        }
        if (h.dia().isAfter(hoy)) {
            return DayStatus.FUTURO;
        }
        if (h.horario() == null) {
            return DayStatus.SIN_HORARIO;
        }
        WorkHours horas = h.horario().dias().get(h.dia().getDayOfWeek());
        if (horas == null) {
            return DayStatus.NO_LABORABLE;
        }
        if (h.feriado()) {
            return DayStatus.FERIADO;
        }
        if (h.justificado()) {
            return DayStatus.JUSTIFICADO;
        }
        if (h.marco()) {
            return DayStatus.ASISTIO;
        }
        if (h.dia().equals(hoy) && ahora.isBefore(salida(h.dia(), horas))) {
            return DayStatus.PENDIENTE;
        }
        return DayStatus.AUSENTE;
    }

    /** ¿Ya pasaron la hora de entrada y la gracia? (para avisar «no ha marcado» antes de que termine el día) */
    public boolean yaDebiaEntrar(LocalDate dia, WorkSchedule horario, Instant ahora) {
        WorkHours horas = horario == null ? null : horario.dias().get(dia.getDayOfWeek());
        if (horas == null) {
            return false;
        }
        Instant limite = dia.atTime(horas.entrada()).plusMinutes(horario.toleranciaMin()).atZone(zonaHoraria).toInstant();
        return !ahora.isBefore(limite);
    }

    /** ¿Ya pasó la hora de salida de ese día? (para avisar «te falta marcar la salida») */
    public boolean yaDebiaSalir(LocalDate dia, WorkSchedule horario, Instant ahora) {
        WorkHours horas = horario == null ? null : horario.dias().get(dia.getDayOfWeek());
        return horas != null && !ahora.isBefore(salida(dia, horas));
    }

    /** La hora de salida de ese día; si es menor que la entrada, la jornada termina al día siguiente. */
    private Instant salida(LocalDate dia, WorkHours horas) {
        LocalDateTime fin = dia.atTime(horas.salida());
        if (!horas.salida().isAfter(horas.entrada())) {
            fin = fin.plusDays(1);
        }
        return fin.atZone(zonaHoraria).toInstant();
    }
}
