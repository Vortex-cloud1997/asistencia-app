package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeLocation;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
        OfficeLocation oficina = company.oficina();
        entidad.officeLat = oficina == null ? null : BigDecimal.valueOf(oficina.latitud()).setScale(6, RoundingMode.HALF_UP);
        entidad.officeLng = oficina == null ? null : BigDecimal.valueOf(oficina.longitud()).setScale(6, RoundingMode.HALF_UP);
        entidad.officeRadiusM = oficina == null ? null : oficina.radioMetros();
    }

    private static Company toDomain(CompanyEntity e) {
        OfficeLocation oficina = e.officeLat == null
                ? null
                : new OfficeLocation(e.officeLat.doubleValue(), e.officeLng.doubleValue(), e.officeRadiusM);
        return new Company(e.id, e.code, e.name, e.logoPath, e.primaryColor, e.active, e.punchMode, oficina);
    }
}
