package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.CompanyRules;

import java.util.Optional;

public interface CompanyRulesRepository {

    /** Vacío si la empresa nunca guardó las suyas. */
    Optional<CompanyRules> deEmpresa(Long companyId);

    /** Igual, bloqueando la fila de la empresa hasta el fin de la transacción. */
    Optional<CompanyRules> deEmpresaParaCambiar(Long companyId);

    void guardar(Long companyId, CompanyRules reglas);
}
