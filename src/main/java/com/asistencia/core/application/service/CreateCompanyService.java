package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.CreateCompanyUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import com.asistencia.core.domain.model.Company;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class CreateCompanyService implements CreateCompanyUseCase {

    private final CompanyRepository companies;

    public CreateCompanyService(CompanyRepository companies) {
        this.companies = companies;
    }

    @Override
    @Transactional
    public CreatedCompany create(NewCompany request) {
        Company company = Company.create(request.code(), request.name(), request.primaryColor());
        if (companies.byCode(company.code()).isPresent()) {
            throw new AttendanceException(Reason.EMPRESA_YA_EXISTE);
        }
        Company created = companies.insert(company);
        return new CreatedCompany(created.code(), created.name());
    }
}
