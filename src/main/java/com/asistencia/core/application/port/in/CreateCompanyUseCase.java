package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

/** Operador: da de alta una empresa nueva. */
public interface CreateCompanyUseCase {

    /** Nace con su sede principal; el alta queda como primera fila de su bitácora. */
    CreatedCompany create(NewCompany company, Actor quien, String ip);

    record NewCompany(String code, String name, String primaryColor) {
    }

    record CreatedCompany(String code, String name) {
    }
}
