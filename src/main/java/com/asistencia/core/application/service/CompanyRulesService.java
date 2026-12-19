package com.asistencia.core.application.service;

import com.asistencia.core.application.CompanyRulesProvider;
import com.asistencia.core.application.port.in.CompanyRulesUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRulesRepository;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.CompanyRules;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.Map;

@ApplicationScoped
public class CompanyRulesService implements CompanyRulesUseCase {

    private final CompanyRulesProvider reglas;
    private final CompanyRulesRepository repositorio;
    private final AuditLog auditoria;
    private final Clock reloj;

    public CompanyRulesService(CompanyRulesProvider reglas, CompanyRulesRepository repositorio, AuditLog auditoria,
                               Clock reloj) {
        this.reglas = reglas;
        this.repositorio = repositorio;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public RulesView actuales(Long companyId) {
        return vista(reglas.de(companyId));
    }

    @Override
    @Transactional
    public RulesView cambiar(Long companyId, ChangeRules cambio, Actor quien, String ip) {
        CompanyRules antes = reglas.paraCambiar(companyId);   // bloqueada: dos cambios a la vez van en fila
        CompanyRules despues = antes.cambiadas(cambio.minIntervalSeconds(), cambio.maxWorkdayHours(),
                cambio.outOfZone(), cambio.validateNetwork(), cambio.version());
        Map<String, AuditEntry.Change> cambios = antes.diferenciasCon(despues);
        if (cambios.isEmpty()) {
            return vista(antes);   // nada que guardar ni que auditar
        }
        repositorio.guardar(companyId, despues);
        // El acta va en la misma transacción: si no se guarda el cambio, tampoco queda el acta (y al revés)
        auditoria.registrar(AuditEntry.nueva(companyId, quien, CoreAuditAction.COMPANY_RULES_UPDATED, companyId,
                null, cambios, ip, reloj.instant()));
        return vista(despues);
    }

    private static RulesView vista(CompanyRules r) {
        return new RulesView(r.intervaloMinimo().toSeconds(), r.duracionMaxima().toHours(), r.fueraDeZona(),
                r.validarRed(), r.version(), r.version() == 0);
    }
}
