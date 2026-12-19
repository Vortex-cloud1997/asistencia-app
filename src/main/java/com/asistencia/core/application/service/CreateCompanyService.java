package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.CreateCompanyUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

@ApplicationScoped
public class CreateCompanyService implements CreateCompanyUseCase {

    private final CompanyRepository companies;
    private final OfficeSiteRepository sedes;
    private final AuditLog auditoria;
    private final Clock reloj;

    public CreateCompanyService(CompanyRepository companies, OfficeSiteRepository sedes, AuditLog auditoria,
                                Clock reloj) {
        this.companies = companies;
        this.sedes = sedes;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public CreatedCompany create(NewCompany request, Actor quien, String ip) {
        Company company = Company.create(request.code(), request.name(), request.primaryColor());
        if (companies.byCode(company.code()).isPresent()) {
            throw new DomainException(CoreError.EMPRESA_YA_EXISTE);
        }
        Company created = companies.insert(company);
        sedes.guardar(OfficeSite.principalDe(created.id()));   // toda empresa nace con su sede principal
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("code", Change.nuevo(created.code()));
        cambios.put("name", Change.nuevo(created.name()));
        cambios.put("primaryColor", Change.nuevo(created.primaryColor()));
        auditoria.registrar(AuditEntry.nueva(created.id(), quien, CoreAuditAction.COMPANY_CREATED, created.id(), null,
                cambios, ip, reloj.instant()));
        return new CreatedCompany(created.code(), created.name());
    }
}
