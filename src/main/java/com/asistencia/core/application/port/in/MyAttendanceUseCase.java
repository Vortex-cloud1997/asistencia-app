package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.DayStatus;
import com.asistencia.core.domain.model.LeaveRequest.LeaveType;
import com.asistencia.core.domain.model.PunchCorrection.Reason;
import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Lo que el empleado ve de sí mismo en su app: lo mismo que ve RR. HH. (mismo clasificador, mismos totales que las
 * novedades de nómina). Siempre de quien tiene la sesión: no hay id que cambiar.
 */
public interface MyAttendanceUseCase {

    /** Meses hacia atrás que puede ver, además del actual. */
    int MESES_ATRAS = 2;

    MyMonth delMes(Long companyId, Long employeeId, YearMonth mes);

    MyToday deHoy(Long companyId, Long employeeId);

    /**
     * @param controlled false = cargo de confianza: sin atrasos ni ausencias (los conteos van null)
     * @param totals     los mismos números que la fila de las novedades de nómina de ese mes
     * @param days       todos los días del mes, del 1 al último (los de fuera de su empleo, NO_APLICA)
     */
    record MyMonth(YearMonth month, boolean controlled, MyTotals totals, List<MyDay> days) {
    }

    record MyTotals(Integer workingDays, Integer attendedDays, Integer justifiedDays, Integer absentDays,
                    int lateCount, int lateMinutes, int incompleteWorkdays) {
    }

    /**
     * @param minutesLate solo en un día ASISTIO con horario (0 = a tiempo)
     * @param holiday     nombre del feriado, si lo es
     * @param leaveType   tipo del permiso que lo justifica, si hay
     * @param punches     sus marcas de ese día, también las anuladas (tachadas)
     */
    record MyDay(LocalDate date, DayStatus status, Integer minutesLate, String holiday, LeaveType leaveType,
                 List<MyPunch> punches) {
    }

    /**
     * Una marca suya, sin coordenadas: la sede, si fue desde casa y si tiene foto.
     *
     * @param reason motivo de la corrección que la creó (manual) o la anuló; null si no
     */
    record MyPunch(PunchType type, Instant at, PunchOrigin origin, String site, boolean otherSite,
                   boolean remoteWork, boolean withPhoto, boolean annulled, Reason reason) {
    }

    /** La línea de hoy en la pantalla principal y los avisos que correspondan. */
    record MyToday(MyDay today, List<Notice> notices) {
    }

    enum Notice {
        /** Ya pasó su hora de entrada (con la gracia) y no tiene marcas hoy. */
        FALTA_ENTRADA,
        /** Su última marca de hoy es una entrada y ya pasó su hora de salida. */
        FALTA_SALIDA,
        /** Ayer quedó una jornada sin salida: que pida la corrección a RR. HH. */
        AYER_SIN_SALIDA
    }
}
