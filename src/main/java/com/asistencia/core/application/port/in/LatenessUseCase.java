package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.LeaveRequest.LeaveType;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Atrasos y ausencias de un día: los calcula el backend con el horario, los feriados, los permisos y los períodos
 * laborales de ese día. El panel solo los muestra.
 */
public interface LatenessUseCase {

    LatenessReport delDia(Long companyId, LocalDate fecha);

    /**
     * @param configured false si la empresa no tenía horario ese día (no hay atrasos: el panel lo avisa)
     * @param workingDay false si ese día no se trabaja según el horario (las marcas se ven, sin atrasos)
     * @param holiday    el nombre del feriado, si ese día es feriado de la empresa (nadie queda ausente)
     * @param start      hora de entrada de ese día (null si no se trabaja o no hay horario)
     * @param missing    quienes no han marcado y ya debían (ver {@link MissingEmployee})
     * @param justified  quienes tienen un permiso aprobado ese día (no son ausencia)
     */
    record LatenessReport(boolean configured, boolean workingDay, String holiday, LocalTime start,
                          Integer toleranceMinutes, List<EmployeeLateness> employees, List<MissingEmployee> missing,
                          List<JustifiedEmployee> justified) {
    }

    /**
     * Con control de horario, trabajando en la empresa ese día, sin feriado ni permiso, que no marcó nada, cuando ya
     * pasaron su hora de entrada y la gracia.
     *
     * @param absent true si su jornada ya terminó: es ausencia; false = todavía puede llegar (pendiente)
     */
    record MissingEmployee(Long employeeId, String code, String name, boolean absent) {
    }

    record JustifiedEmployee(Long employeeId, String code, String name, LeaveType leaveType) {
    }

    /**
     * Una fila por empleado que marcó ENTRADA ese día.
     *
     * @param minutesLate null si no aplica (sin horario, día no laborable, feriado, permiso o sin control de
     *                    horario); 0 = a tiempo
     * @param exempt      sin control de horario (cargo de confianza)
     */
    record EmployeeLateness(Long employeeId, Integer minutesLate, boolean exempt) {
    }
}
