package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.puerto.entrada.CreateCompanyUseCase;
import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Company;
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
            throw new AsistenciaException(Motivo.EMPRESA_YA_EXISTE);
        }
        Company created = companies.insert(company);
        return new CreatedCompany(created.code(), created.name());
    }
}
