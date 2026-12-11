package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.Administrator;

import java.util.Optional;

public interface AdministratorRepository {

    /** Por el correo ya normalizado. */
    Optional<Administrator> porCorreo(String correo);

    Optional<Administrator> porId(Long id);

    /** Inserta si no tiene id; si lo tiene, actualiza contraseña y estado. */
    Administrator guardar(Administrator administrator);
}
