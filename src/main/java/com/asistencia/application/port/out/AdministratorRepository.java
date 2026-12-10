package com.asistencia.application.port.out;

import com.asistencia.domain.model.Administrator;

import java.util.Optional;

public interface AdministratorRepository {

    /** Por el correo ya normalizado. */
    Optional<Administrator> porCorreo(String correo);

    Optional<Administrator> porId(Long id);

    /** Inserta si no tiene id; si lo tiene, actualiza contraseña y estado. */
    Administrator guardar(Administrator administrator);
}
