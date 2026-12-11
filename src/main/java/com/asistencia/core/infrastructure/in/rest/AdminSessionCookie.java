package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.AdminRules;
import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.shared.infrastructure.rest.SecureCookies;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.NewCookie;

/** Cookie del panel. Distinta de la del celular para que las dos sesiones nunca se crucen. */
@ApplicationScoped
public class AdminSessionCookie {

    public static final String NOMBRE = "admin_session";

    private final boolean segura;
    private final int segundosDeVida;

    public AdminSessionCookie(AttendanceConfig config, AdminRules reglas) {
        this.segura = config.sesion().cookieSegura();
        this.segundosDeVida = (int) reglas.inactividad().toSeconds();
    }

    public NewCookie crear(String valor) {
        return SecureCookies.create(NOMBRE, valor, segundosDeVida, segura);
    }

    public NewCookie borrar() {
        return SecureCookies.delete(NOMBRE, segura);
    }
}
