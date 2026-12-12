package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.Company;

import java.util.Optional;

public interface CompanyRepository {

    Optional<Company> byCode(String code);

    Optional<Company> byId(Long id);

    long countActive();

    /** Inserta una empresa nueva y la devuelve con su id. */
    Company insert(Company company);

    /** Guarda el modo de marcación y la ubicación de la oficina (lo único que cambia después del alta). */
    void updatePunchMode(Company company);
}
