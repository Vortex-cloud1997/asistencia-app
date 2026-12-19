package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.Company;

import java.util.Optional;

public interface CompanyRepository {

    Optional<Company> byCode(String code);

    Optional<Company> byId(Long id);

    /**
     * Bloquea la fila de la empresa hasta el fin de la transacción (SELECT ... FOR UPDATE): los cambios que primero
     * revisan y después guardan (como «¿la fecha está libre?» de los feriados) van en fila. Solo dentro de una
     * transacción. Las marcaciones no la tocan.
     */
    void lock(Long id);

    long countActive();

    /** Inserta una empresa nueva y la devuelve con su id. */
    Company insert(Company company);

    /** Guarda el modo de marcación (lo único que cambia después del alta). */
    void updatePunchMode(Company company);
}
