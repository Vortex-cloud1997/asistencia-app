package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.CompanyRulesRepository;
import com.asistencia.core.domain.model.CompanyRules;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

@ApplicationScoped
public class CompanyRulesRepositoryJpa implements CompanyRulesRepository, PanacheRepositoryBase<CompanyRulesEntity, Long> {

    private final Clock reloj;

    public CompanyRulesRepositoryJpa(Clock reloj) {
        this.reloj = reloj;
    }

    @Override
    public Optional<CompanyRules> deEmpresa(Long companyId) {
        return findByIdOptional(companyId).map(CompanyRulesRepositoryJpa::aDominio);
    }

    @Override
    public Optional<CompanyRules> deEmpresaParaCambiar(Long companyId) {
        // Se bloquea la empresa, que siempre existe: así también van en fila dos primeros guardados
        getEntityManager().find(CompanyEntity.class, companyId, LockModeType.PESSIMISTIC_WRITE);
        return deEmpresa(companyId);
    }

    @Override
    public void guardar(Long companyId, CompanyRules reglas) {
        CompanyRulesEntity e = findByIdOptional(companyId).orElseGet(() -> {
            CompanyRulesEntity nueva = new CompanyRulesEntity();
            nueva.companyId = companyId;
            return nueva;
        });
        e.intervaloMinimoS = (int) reglas.intervaloMinimo().toSeconds();
        e.duracionMaxJornadaH = (int) reglas.duracionMaxima().toHours();
        e.fueraDeZona = reglas.fueraDeZona();
        e.validarRed = reglas.validarRed();
        e.version = reglas.version();
        e.actualizadoEn = reloj.instant();
        persist(e);
    }

    private static CompanyRules aDominio(CompanyRulesEntity e) {
        return new CompanyRules(Duration.ofSeconds(e.intervaloMinimoS), Duration.ofHours(e.duracionMaxJornadaH),
                e.fueraDeZona, e.validarRed, e.version);
    }
}
