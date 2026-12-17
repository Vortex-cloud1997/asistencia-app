package com.asistencia.core.application.port.in;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Atrasos de un día: los calcula el backend con el horario que regía ese día. El panel solo los muestra. */
public interface LatenessUseCase {

    LatenessReport delDia(Long companyId, LocalDate fecha);

    /**
     * @param configured false si la empresa no tenía horario ese día (no hay atrasos: el panel lo avisa)
     * @param workingDay false si ese día no se trabaja según el horario (las marcas se ven, sin atrasos)
     * @param start      hora de entrada de ese día (null si no se trabaja o no hay horario)
     * @param missing    quienes debían haber marcado ENTRADA y no lo hicieron (ver {@link MissingEmployee})
     */
    record LatenessReport(boolean configured, boolean workingDay, LocalTime start, Integer toleranceMinutes,
                          List<EmployeeLateness> employees, List<MissingEmployee> missing) {
    }

    /**
     * Activo, con control de horario, que ya había empezado a marcar antes y que no marcó ENTRADA ese día, cuando
     * ya pasaron la hora de entrada y la gracia. Quien nunca marcó no aparece: sin fecha de ingreso en los datos,
     * no se sabe desde cuándo debe marcar.
     */
    record MissingEmployee(Long employeeId, String code, String name) {
    }

    /**
     * Una fila por empleado que marcó ENTRADA ese día.
     *
     * @param minutesLate null si no aplica (sin horario, día no laborable o sin control de horario); 0 = a tiempo
     * @param exempt      sin control de horario (cargo de confianza)
     */
    record EmployeeLateness(Long employeeId, Integer minutesLate, boolean exempt) {
    }
}
