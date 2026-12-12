package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.CompanyBrandingUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class CompanyBrandingService implements CompanyBrandingUseCase {

    private final CompanyRepository companies;

    public CompanyBrandingService(CompanyRepository companies) {
        this.companies = companies;
    }

    @Override
    public CompanyBranding branding(String code) {
        return companies.byCode(code)
                .filter(Company::active)
                .map(CompanyBrandingService::toBranding)
                .orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
    }

    static CompanyBranding toBranding(Company company) {
        return new CompanyBranding(company.code(), company.name(), company.logoPath(), company.primaryColor(),
                company.punchMode().name());
    }
}
