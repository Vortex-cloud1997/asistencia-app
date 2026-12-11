package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.shared.infrastructure.rest.SecureCookies;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.NewCookie;

/** La cookie solo lleva un valor aleatorio; la sesión vive en el servidor. */
@ApplicationScoped
public class SessionCookie {

    public static final String NOMBRE = "sesion";

    private final boolean segura;
    private final int segundosDeVida;

    public SessionCookie(AttendanceConfig config) {
        this.segura = config.sesion().cookieSegura();
        this.segundosDeVida = (int) config.sesion().inactividad().toSeconds();
    }

    /** Misma vida que la inactividad permitida, para que la cookie no cierre antes una sesión activa. */
    public NewCookie crear(String valor) {
        return SecureCookies.create(NOMBRE, valor, segundosDeVida, segura);
    }

    public NewCookie borrar() {
        return SecureCookies.delete(NOMBRE, segura);
    }
}
