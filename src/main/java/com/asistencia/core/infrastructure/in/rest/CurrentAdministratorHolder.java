package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import jakarta.enterprise.context.RequestScoped;

/** La administradora de esta petición, validada por {@link AdminSessionFilter}. */
@RequestScoped
public class CurrentAdministratorHolder {

    private CurrentAdministrator actual;

    void establecer(CurrentAdministrator administradora) {
        this.actual = administradora;
    }

    public CurrentAdministrator actual() {
        if (actual == null) {
            throw new IllegalStateException("Endpoint sin @AdminOnly");
        }
        return actual;
    }
}
