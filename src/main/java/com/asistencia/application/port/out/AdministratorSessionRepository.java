package com.asistencia.application.port.out;

import com.asistencia.domain.model.AdministratorSession;
import com.asistencia.domain.model.AdministratorSession.RevokeReason;

import java.time.Instant;
import java.util.Optional;

public interface AdministratorSessionRepository {

    Optional<AdministratorSession> porHuella(String tokenHash);

    void guardar(AdministratorSession session);

    void revocarActivas(Long administratorId, Instant ahora, RevokeReason motivo);
}
