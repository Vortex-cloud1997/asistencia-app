package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.Administrator;

import java.util.List;
import java.util.Optional;

public interface AdministratorRepository {

    /** Por el correo ya normalizado. */
    Optional<Administrator> porCorreo(String correo);

    Optional<Administrator> porId(Long id);

    /** Todas las de una empresa (activas e inactivas), por nombre. */
    List<Administrator> deEmpresa(Long companyId);

    /**
     * Las administradoras con rol ADMIN activas de la empresa, con sus filas bloqueadas hasta el fin de la
     * transacción: dos cambios en paralelo no pueden dejar a la empresa sin ninguna.
     */
    List<Administrator> adminsActivasParaCambiar(Long companyId);

    /** Inserta si no tiene id; si lo tiene, actualiza contraseña, rol y estado. */
    Administrator guardar(Administrator administrator);
}
