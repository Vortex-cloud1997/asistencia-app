package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.shared.infrastructure.rest.SecureCookies;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.NewCookie;

/**
 * Secreto del celular registrado (solo lo usa un modo que exija el mismo celular, como el escritorio).
 * Es una cookie y no localStorage: Safari puede borrar el almacenamiento de un sitio, y entonces el
 * empleado quedaría bloqueado hasta que soporte libere su celular.
 */
@ApplicationScoped
public class DeviceCookie {

    public static final String NOMBRE = "dispositivo";

    /** 400 días: el máximo que aceptan los navegadores para una cookie. */
    private static final int VIDA_SEGUNDOS = 400 * 24 * 3600;

    private final boolean segura;

    public DeviceCookie(AttendanceConfig config) {
        this.segura = config.sesion().cookieSegura();
    }

    public NewCookie crear(String secreto) {
        return SecureCookies.create(NOMBRE, secreto, VIDA_SEGUNDOS, segura);
    }
}
