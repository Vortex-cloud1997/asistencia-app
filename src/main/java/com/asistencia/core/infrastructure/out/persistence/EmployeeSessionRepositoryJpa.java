package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.core.domain.model.EmployeeSession;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class EmployeeSessionRepositoryJpa implements EmployeeSessionRepository, PanacheRepository<EmployeeSessionEntity> {

    @Override
    public Optional<EmployeeSession> byTokenHash(String tokenHash) {
        return find("tokenHash", tokenHash).firstResultOptional().map(EmployeeSessionRepositoryJpa::toDomain);
    }

    @Override
    public Optional<EmployeeSession> byId(Long id) {
        return findByIdOptional(id).map(EmployeeSessionRepositoryJpa::toDomain);
    }

    @Override
    public void revokeActive(Long employeeId, Instant now, RevokeReason reason) {
        update("revokedAt = ?1, revokeReason = ?2 where employeeId = ?3 and revokedAt is null",
                now, reason, employeeId);
    }

    @Override
    public void revokeActive(Long employeeId, Channel channel, Instant now, RevokeReason reason) {
        update("revokedAt = ?1, revokeReason = ?2 where employeeId = ?3 and channel = ?4 and revokedAt is null",
                now, reason, employeeId, channel);
    }

    @Override
    public void save(EmployeeSession session) {
        EmployeeSessionEntity entity = session.id() == null ? new EmployeeSessionEntity() : findById(session.id());
        if (session.id() == null) {
            entity.companyId = session.companyId();
            entity.employeeId = session.employeeId();
            entity.channel = session.channel();
            entity.tokenHash = session.tokenHash();
            entity.createdAt = session.createdAt();
        }
        entity.lastActivityAt = session.lastActivityAt();
        entity.revokedAt = session.revokedAt();
        entity.revokeReason = session.revokeReason();
        if (session.id() == null) {
            persist(entity);
        }
    }

    private static EmployeeSession toDomain(EmployeeSessionEntity e) {
        return new EmployeeSession(e.id, e.companyId, e.employeeId, e.channel, e.tokenHash, e.createdAt,
                e.lastActivityAt, e.revokedAt, e.revokeReason);
    }
}
