package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.AdministratorSessionRepository;
import com.asistencia.core.domain.model.AdministratorSession.RevokeReason;
import com.asistencia.core.domain.model.AdministratorSession;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class AdministratorSessionRepositoryJpa
        implements AdministratorSessionRepository, PanacheRepository<AdministratorSessionEntity> {

    @Override
    public Optional<AdministratorSession> porHuella(String tokenHash) {
        return find("tokenHash", tokenHash).firstResultOptional().map(AdministratorSessionRepositoryJpa::aDominio);
    }

    @Override
    public void guardar(AdministratorSession s) {
        AdministratorSessionEntity entidad = s.id() == null ? new AdministratorSessionEntity() : findById(s.id());
        if (s.id() == null) {
            entidad.administratorId = s.administratorId();
            entidad.tokenHash = s.tokenHash();
            entidad.createdAt = s.creadaEn();
        }
        entidad.lastActivityAt = s.ultimaActividad();
        entidad.revokedAt = s.revocadaEn();
        entidad.revokeReason = s.motivoRevocacion();
        if (s.id() == null) {
            persist(entidad);
        }
    }

    @Override
    public void revocarActivas(Long administratorId, Instant ahora, RevokeReason motivo) {
        update("revokedAt = ?1, revokeReason = ?2 where administratorId = ?3 and revokedAt is null",
                ahora, motivo, administratorId);
    }

    private static AdministratorSession aDominio(AdministratorSessionEntity e) {
        return new AdministratorSession(e.id, e.administratorId, e.tokenHash, e.createdAt, e.lastActivityAt,
                e.revokedAt, e.revokeReason);
    }
}
