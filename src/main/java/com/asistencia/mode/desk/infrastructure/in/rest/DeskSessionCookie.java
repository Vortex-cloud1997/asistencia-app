package com.asistencia.mode.desk.infrastructure.in.rest;

import com.asistencia.core.application.SessionRules;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.shared.infrastructure.rest.SecureCookies;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.NewCookie;

/** Cookie de la sesión de la PC. Distinta de la del celular ({@code sesion}): las dos conviven. */
@ApplicationScoped
public class DeskSessionCookie {

    public static final String NOMBRE = "sesion_pc";

    private final boolean segura;
    private final int segundosDeVida;

    public DeskSessionCookie(AttendanceConfig config, SessionRules reglas) {
        this.segura = config.sesion().cookieSegura();
        this.segundosDeVida = (int) reglas.inactividadDe(Channel.DESK).toSeconds();
    }

    public NewCookie crear(String valor) {
        return SecureCookies.create(NOMBRE, valor, segundosDeVida, segura);
    }

    public NewCookie borrar() {
        return SecureCookies.delete(NOMBRE, segura);
    }
}
