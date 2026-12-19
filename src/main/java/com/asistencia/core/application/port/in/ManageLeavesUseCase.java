package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.LeaveRequest.LeaveStatus;
import com.asistencia.core.domain.model.LeaveRequest.LeaveType;

import java.time.LocalDate;
import java.util.List;

/**
 * Permisos (justificaciones) de los empleados de la empresa de la sesión. Hoy los registra la ADMIN y quedan
 * aprobados; un día cubierto por un permiso aprobado no es ausencia. Pueden ser de fechas pasadas (el certificado
 * llega después). Cada cambio queda en la bitácora, sin la observación.
 */
public interface ManageLeavesUseCase {

    /** Los del empleado desde el inicio del mes pasado (lo que pesa en la nómina), por fecha. */
    List<LeaveView> listar(Long companyId, Long employeeId);

    LeaveView registrar(Long companyId, Long employeeId, LeaveType tipo, LocalDate desde, LocalDate hasta,
                        String observacion, Actor quien, String ip);

    /** No se borra: queda ANULADO y esos días vuelven a contar. */
    void anular(Long companyId, Long leaveId, Actor quien, String ip);

    record LeaveView(Long id, LeaveType type, LocalDate from, LocalDate to, LeaveStatus status, String note) {
    }
}
