package com.asistencia.core.application.port.in;

import java.time.LocalDate;
import java.util.List;

/**
 * Novedades de nómina de un período, por empleado: lo calcula el backend con el horario, los feriados, los permisos
 * y los períodos laborales de cada día. El panel solo lo muestra y lo exporta.
 */
public interface AttendanceSummaryUseCase {

    /** Como mucho este número de días por consulta (un mes largo y algo más). */
    int DIAS_MAXIMOS = 62;

    PeriodSummary delPeriodo(Long companyId, LocalDate desde, LocalDate hasta);

    /**
     * @param configured false si la empresa no tuvo horario en ningún día del período (no hay atrasos ni ausencias
     *                   que contar)
     */
    record PeriodSummary(LocalDate from, LocalDate to, boolean configured, List<EmployeeSummary> employees) {
    }

    /**
     * Una fila por persona que trabajó en la empresa algún día del período (también quien ya está de baja), por
     * nombre. Los conteos de días son null para los cargos de confianza.
     *
     * @param active             sigue activo hoy
     * @param leftOn             si está de baja, su último día
     * @param workingDays        días laborables = attendedDays + justifiedDays + absentDays + pendingDays
     * @param attendedDays       días laborables con al menos una marcación
     * @param justifiedDays      días laborables cubiertos por un permiso aprobado
     * @param absentDays         ausencias: días laborables sin ninguna marcación ni permiso
     * @param pendingDays        hoy, todavía sin marcar y antes de su hora de salida (0 o 1)
     * @param restDaysWorked     días de descanso (fin de semana o feriado) en que marcó (para horas extras)
     * @param lateCount          días con atraso
     * @param lateMinutes        minutos de atraso sumados
     * @param incompleteWorkdays jornadas sin SALIDA (sin contar la de hoy)
     * @param workedMinutes      minutos trabajados en jornadas con SALIDA (nunca se inventa una salida)
     */
    record EmployeeSummary(Long employeeId, String code, String name, Long siteId, boolean controlled, boolean active,
                           LocalDate leftOn, Integer workingDays, Integer attendedDays, Integer justifiedDays,
                           Integer absentDays, Integer pendingDays, int restDaysWorked, int lateCount, int lateMinutes,
                           int incompleteWorkdays, long workedMinutes) {
    }
}
