package com.asistencia.application.service;

import com.asistencia.application.port.in.CreateCompanyUseCase;
import com.asistencia.application.port.out.CompanyRepository;
import com.asistencia.domain.exception.AttendanceException;
import com.asistencia.domain.exception.AttendanceException.Reason;
import com.asistencia.domain.model.Company;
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
