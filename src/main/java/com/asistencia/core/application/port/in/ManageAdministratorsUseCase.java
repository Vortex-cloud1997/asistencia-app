package com.asistencia.core.application.port.in;

import java.time.Instant;

/** Operador: da de alta administradoras y les entrega enlaces de acceso. */
public interface ManageAdministratorsUseCase {

    CreatedAdministrator crear(String codigoEmpresa, String nombre, String correo);

    /** Activación si aún no tiene contraseña; restablecimiento si ya la tiene. */
    IssuedLink nuevoEnlace(Long administratorId);

    void desactivar(Long administratorId);

    record CreatedAdministrator(Long id, String name, String email, String activationLink, Instant expiresAt) {
    }

    record IssuedLink(String link, Instant expiresAt) {
    }
}
