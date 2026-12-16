package com.asistencia.core.application;

import com.asistencia.core.application.port.out.CompanyRulesRepository;
import com.asistencia.core.domain.model.CompanyRules;
import jakarta.enterprise.context.ApplicationScoped;

/** Las reglas con las que marca cada empresa: las suyas, o las del despliegue si nunca las guardó. */
@ApplicationScoped
public class CompanyRulesProvider {

    private final CompanyRulesRepository reglas;
    private final CompanyRulesDefaults porDefecto;

    public CompanyRulesProvider(CompanyRulesRepository reglas, CompanyRulesDefaults porDefecto) {
        this.reglas = reglas;
        this.porDefecto = porDefecto;
    }

    public CompanyRules de(Long companyId) {
        return reglas.deEmpresa(companyId).orElse(porDefecto.reglas());
    }

    /** Igual, con la empresa bloqueada hasta el fin de la transacción: dos cambios a la vez van en fila. */
    public CompanyRules paraCambiar(Long companyId) {
        return reglas.deEmpresaParaCambiar(companyId).orElse(porDefecto.reglas());
    }
}
