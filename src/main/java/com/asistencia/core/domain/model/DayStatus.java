package com.asistencia.core.domain.model;

/**
 * Cómo estuvo una persona un día, para la asistencia y la nómina. Lo decide {@code DayClassifier}; ni el panel ni
 * el reporte lo recalculan.
 */
public enum DayStatus {

    /** No trabajaba en la empresa ese día (antes de su ingreso, después de su baja o entre una baja y su reingreso). */
    NO_APLICA,
    /** Cargo de confianza: sus marcas se ven, pero no se le cuenta ni el horario ni la falta. */
    SIN_CONTROL,
    /** Todavía no llega. */
    FUTURO,
    /** La empresa no tenía horario ese día: no se cuentan ausencias (ni atrasos). */
    SIN_HORARIO,
    /** El horario dice que ese día no se trabaja (fin de semana, por ejemplo). */
    NO_LABORABLE,
    FERIADO,
    /** Un permiso aprobado lo cubre (vacaciones, permiso médico…). */
    JUSTIFICADO,
    /** Día laborable con al menos una marcación (en la oficina, en otra sede o en teletrabajo, da igual). */
    ASISTIO,
    /** Hoy, sin marcar todavía, antes de su hora de salida: aún puede llegar. */
    PENDIENTE,
    /** Día laborable sin ninguna marcación. */
    AUSENTE;

    /** Los que forman «días laborables» en la nómina: asistió + justificados + ausencias + pendiente. */
    public boolean esLaborable() {
        return this == ASISTIO || this == JUSTIFICADO || this == AUSENTE || this == PENDIENTE;
    }
}
