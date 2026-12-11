package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.CompanyBrandingUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import com.asistencia.core.domain.model.Company;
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
                .orElseThrow(() -> new AttendanceException(Reason.EMPRESA_NO_ENCONTRADA));
    }

    static CompanyBranding toBranding(Company company) {
        return new CompanyBranding(company.code(), company.name(), company.logoPath(), company.primaryColor());
    }
}
