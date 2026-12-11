package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.QrTokenRepository;
import com.asistencia.core.domain.model.QrToken;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

/** PanacheRepositoryBase porque el id es un UUID, no un Long. */
@ApplicationScoped
public class QrTokenRepositoryJpa implements QrTokenRepository, PanacheRepositoryBase<QrTokenEntity, UUID> {

    @Override
    public void guardar(QrToken token) {
        QrTokenEntity entidad = findById(token.valor());
        if (entidad == null) {
            entidad = new QrTokenEntity();
            entidad.valor = token.valor();
            entidad.empleadoId = token.empleadoId();
            entidad.companyId = token.companyId();
            entidad.sessionId = token.sessionId();
            entidad.ipOrigen = token.ipOrigen();
            entidad.creadoEn = token.creadoEn();
            entidad.expiraEn = token.expiraEn();
            persist(entidad);
        }
        entidad.usadoEn = token.usadoEn();
    }

    @Override
    public Optional<QrToken> porValorParaUsar(UUID valor) {
        // SELECT ... FOR UPDATE
        return findByIdOptional(valor, LockModeType.PESSIMISTIC_WRITE).map(e -> new QrToken(
                e.valor, e.empleadoId, e.companyId, e.sessionId, e.ipOrigen, e.creadoEn, e.expiraEn, e.usadoEn));
    }
}
