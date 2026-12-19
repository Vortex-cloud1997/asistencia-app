package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.time.Instant;

/** Operador: da de alta administradoras y les entrega enlaces de acceso. Todo queda en la bitácora de su empresa. */
public interface ManageAdministratorsUseCase {

    CreatedAdministrator crear(String codigoEmpresa, String nombre, String correo, Actor quien, String ip);

    /** Activación si aún no tiene contraseña; restablecimiento si ya la tiene. La bitácora nunca guarda el enlace. */
    IssuedLink nuevoEnlace(Long administratorId, Actor quien, String ip);

    void desactivar(Long administratorId, Actor quien, String ip);

    record CreatedAdministrator(Long id, String name, String email, String activationLink, Instant expiresAt) {
    }

    record IssuedLink(String link, Instant expiresAt) {
    }
}
