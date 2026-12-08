package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.puerto.entrada.CompanyBrandingUseCase;
import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Company;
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
                .orElseThrow(() -> new AsistenciaException(Motivo.EMPRESA_NO_ENCONTRADA));
    }

    static CompanyBranding toBranding(Company company) {
        return new CompanyBranding(company.code(), company.name(), company.logoPath(), company.primaryColor());
    }
}
