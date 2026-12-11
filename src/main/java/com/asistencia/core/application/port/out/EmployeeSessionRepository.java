package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.core.domain.model.EmployeeSession;

import java.time.Instant;
import java.util.Optional;

public interface EmployeeSessionRepository {

    Optional<EmployeeSession> byTokenHash(String tokenHash);

    Optional<EmployeeSession> byId(Long id);

    /** Revoca las sesiones sin revocar del empleado. */
    void revokeActive(Long employeeId, Instant now, RevokeReason reason);

    /** Inserta si no tiene id; si lo tiene, actualiza actividad y revocación. */
    void save(EmployeeSession session);
}
