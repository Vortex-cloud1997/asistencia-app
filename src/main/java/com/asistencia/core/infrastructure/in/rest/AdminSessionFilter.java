package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.Cookie;
import jakarta.ws.rs.ext.Provider;

/** Exige una sesión válida del panel en todo endpoint marcado con {@link AdminOnly}. */
@Provider
@AdminOnly
@Priority(Priorities.AUTHENTICATION)
public class AdminSessionFilter implements ContainerRequestFilter {

    private final AdminAccessUseCase acceso;
    private final CurrentAdministratorHolder administradora;

    public AdminSessionFilter(AdminAccessUseCase acceso, CurrentAdministratorHolder administradora) {
        this.acceso = acceso;
        this.administradora = administradora;
    }

    @Override
    public void filter(ContainerRequestContext peticion) {
        Cookie cookie = peticion.getCookies().get(AdminSessionCookie.NOMBRE);
        administradora.establecer(acceso.actual(cookie == null ? null : cookie.getValue()));
    }
}
