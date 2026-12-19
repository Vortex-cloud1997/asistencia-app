package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.LeaveRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Los permisos (justificaciones) de los empleados. */
public interface LeaveRequestRepository {

    /** Los del empleado que terminan ese día o después, por fecha de inicio (todos los estados). */
    List<LeaveRequest> delEmpleadoDesde(Long employeeId, LocalDate desde);

    /** Los APROBADOS de la empresa que tocan el rango (incluido). Para el reporte y las ausencias. */
    List<LeaveRequest> aprobadosEntre(Long companyId, LocalDate desde, LocalDate hasta);

    Optional<LeaveRequest> deLaEmpresa(Long companyId, Long leaveId);

    /** Inserta uno nuevo o guarda el cambio de estado de uno existente. */
    LeaveRequest guardar(LeaveRequest permiso);
}
