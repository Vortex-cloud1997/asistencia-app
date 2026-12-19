package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.domain.model.Company;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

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
    public void lock(Long id) {
        // SELECT ... FOR UPDATE
        findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    @Override
    public Optional<Company> byId(Long id) {
        return findByIdOptional(id).map(CompanyRepositoryJpa::toDomain);
    }

    @Override
    public long countActive() {
        return count("active", true);
    }

    @Override
    public Company insert(Company company) {
        CompanyEntity entidad = new CompanyEntity();
        entidad.code = company.code();
        entidad.name = company.name();
        entidad.logoPath = company.logoPath();
        entidad.primaryColor = company.primaryColor();
        entidad.active = company.active();
        persist(entidad);
        return toDomain(entidad);
    }

    @Override
    public void updatePunchMode(Company company) {
        CompanyEntity entidad = findById(company.id());
        entidad.punchMode = company.punchMode();
    }

    private static Company toDomain(CompanyEntity e) {
        return new Company(e.id, e.code, e.name, e.logoPath, e.primaryColor, e.active, e.punchMode);
    }
}
