package com.asistencia.core.application.port.in;

import java.time.LocalDate;
import java.util.List;

/**
 * Resumen de asistencia de un período por empleado, para la nómina: lo calcula el backend con el horario que regía
 * cada día. El panel solo lo muestra y lo exporta.
 */
public interface AttendanceSummaryUseCase {

    /** Como mucho este número de días por consulta (un mes largo y algo más). */
    int DIAS_MAXIMOS = 62;

    PeriodSummary delPeriodo(Long companyId, LocalDate desde, LocalDate hasta);

    /**
     * @param configured false si la empresa no tuvo horario en ningún día del período (no hay atrasos ni días
     *                   sin marcar que contar)
     */
    record PeriodSummary(LocalDate from, LocalDate to, boolean configured, List<EmployeeSummary> employees) {
    }

    /**
     * Una fila por empleado activo, por nombre.
     *
     * @param controlled         false = cargo de confianza: sin atrasos ni días sin marcar (vienen null)
     * @param workingDays        días en que debía marcar (desde su primera marcación; hoy, pasada la entrada y la
     *                           gracia)
     * @param daysWithEntry      días con al menos una ENTRADA
     * @param daysWithoutPunch   días en que debía marcar y no marcó ENTRADA
     * @param lateCount          días con atraso
     * @param lateMinutes        minutos de atraso sumados
     * @param incompleteWorkdays jornadas sin SALIDA (sin contar la de hoy)
     * @param workedMinutes      minutos trabajados en jornadas con SALIDA (nunca se inventa una salida)
     */
    record EmployeeSummary(Long employeeId, String code, String name, Long siteId, boolean controlled,
                           Integer workingDays, int daysWithEntry, Integer daysWithoutPunch, int lateCount,
                           int lateMinutes, int incompleteWorkdays, long workedMinutes) {
    }
}
