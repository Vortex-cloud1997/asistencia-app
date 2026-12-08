package com.asistencia.infraestructura.salida.persistencia;

import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.dominio.modelo.Company;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class CompanyRepositoryJpa implements CompanyRepository, PanacheRepository<CompanyEntity> {

    @Override
    public Optional<Company> byCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return find("code", code).firstResultOptional().map(CompanyRepositoryJpa::toDomain);
    }

    @Override
    public Optional<Company> byId(Long id) {
        return findByIdOptional(id).map(CompanyRepositoryJpa::toDomain);
    }

    @Override
    public long countActive() {
        return count("active", true);
    }

    private static Company toDomain(CompanyEntity e) {
        return new Company(e.id, e.code, e.name, e.logoPath, e.primaryColor, e.active);
    }
}
