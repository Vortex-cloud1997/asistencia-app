package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.AccessLinkRepository;
import com.asistencia.core.domain.model.AccessLink;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class AccessLinkRepositoryJpa implements AccessLinkRepository, PanacheRepository<AccessLinkEntity> {

    @Override
    public Optional<AccessLink> porHuellaParaUsar(String tokenHash) {
        return find("tokenHash", tokenHash).withLock(LockModeType.PESSIMISTIC_WRITE)
                .firstResultOptional().map(AccessLinkRepositoryJpa::aDominio);
    }

    @Override
    public void guardar(AccessLink link) {
        AccessLinkEntity entidad = link.id() == null ? new AccessLinkEntity() : findById(link.id());
        if (link.id() == null) {
            entidad.administratorId = link.administratorId();
            entidad.tokenHash = link.tokenHash();
            entidad.purpose = link.proposito();
            entidad.createdAt = link.creadoEn();
            entidad.expiresAt = link.venceEn();
        }
        entidad.usedAt = link.usadoEn();
        if (link.id() == null) {
            persist(entidad);
        }
    }

    @Override
    public void anularPendientes(Long administratorId, Instant ahora) {
        update("usedAt = ?1 where administratorId = ?2 and usedAt is null", ahora, administratorId);
    }

    private static AccessLink aDominio(AccessLinkEntity e) {
        return new AccessLink(e.id, e.administratorId, e.tokenHash, e.purpose, e.createdAt, e.expiresAt, e.usedAt);
    }
}
