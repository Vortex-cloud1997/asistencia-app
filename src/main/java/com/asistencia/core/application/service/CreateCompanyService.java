package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.CreateCompanyUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class CreateCompanyService implements CreateCompanyUseCase {

    private final CompanyRepository companies;
    private final OfficeSiteRepository sedes;

    public CreateCompanyService(CompanyRepository companies, OfficeSiteRepository sedes) {
        this.companies = companies;
        this.sedes = sedes;
    }

    @Override
    @Transactional
    public CreatedCompany create(NewCompany request) {
        Company company = Company.create(request.code(), request.name(), request.primaryColor());
        if (companies.byCode(company.code()).isPresent()) {
            throw new DomainException(CoreError.EMPRESA_YA_EXISTE);
        }
        Company created = companies.insert(company);
        sedes.guardar(OfficeSite.principalDe(created.id()));   // toda empresa nace con su sede principal
        return new CreatedCompany(created.code(), created.name());
    }
}
