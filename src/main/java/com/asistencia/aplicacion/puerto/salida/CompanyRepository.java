package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.Company;

import java.util.Optional;

public interface CompanyRepository {

    Optional<Company> byCode(String code);

    Optional<Company> byId(Long id);

    long countActive();
}
