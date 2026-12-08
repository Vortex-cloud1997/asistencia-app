package com.asistencia.infraestructura.salida.persistencia;

import com.asistencia.aplicacion.puerto.salida.TokenRepositorio;
import com.asistencia.dominio.modelo.TokenQr;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

/** PanacheRepositoryBase porque el id es un UUID, no un Long. */
@ApplicationScoped
public class TokenRepositorioJpa implements TokenRepositorio, PanacheRepositoryBase<TokenQrEntidad, UUID> {

    @Override
    public void guardar(TokenQr token) {
        TokenQrEntidad entidad = findById(token.valor());
        if (entidad == null) {
            entidad = new TokenQrEntidad();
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
    public Optional<TokenQr> porValorParaUsar(UUID valor) {
        // SELECT ... FOR UPDATE
        return findByIdOptional(valor, LockModeType.PESSIMISTIC_WRITE).map(e -> new TokenQr(
                e.valor, e.empleadoId, e.companyId, e.sessionId, e.ipOrigen, e.creadoEn, e.expiraEn, e.usadoEn));
    }
}
