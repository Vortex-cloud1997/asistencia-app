package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.core.domain.model.EmployeeSession;

import java.time.Instant;
import java.util.Optional;

public interface EmployeeSessionRepository {

    Optional<EmployeeSession> byTokenHash(String tokenHash);

    Optional<EmployeeSession> byId(Long id);

    /** Revoca las sesiones sin revocar del empleado, en todos los canales (PIN restablecido, baja). */
    void revokeActive(Long employeeId, Instant now, RevokeReason reason);

    /** Revoca solo la sesión activa de un canal (un ingreso nuevo en ese canal la reemplaza). */
    void revokeActive(Long employeeId, Channel channel, Instant now, RevokeReason reason);

    /** Inserta si no tiene id; si lo tiene, actualiza actividad y revocación. */
    void save(EmployeeSession session);
}
