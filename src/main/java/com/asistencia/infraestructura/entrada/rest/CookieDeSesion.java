package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.infraestructura.configuracion.AsistenciaConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.NewCookie;

/** La cookie solo lleva un valor aleatorio; la sesión vive en el servidor. */
@ApplicationScoped
public class CookieDeSesion {

    public static final String NOMBRE = "sesion";

    private final boolean segura;
    private final int segundosDeVida;

    public CookieDeSesion(AsistenciaConfig config) {
        this.segura = config.sesion().cookieSegura();
        this.segundosDeVida = (int) config.sesion().inactividad().toSeconds();
    }

    /** Misma vida que la inactividad permitida, para que la cookie no cierre antes una sesión activa. */
    public NewCookie crear(String valor) {
        return construir(valor, segundosDeVida);
    }

    public NewCookie borrar() {
        return construir("", 0);
    }

    private NewCookie construir(String valor, int maxAge) {
        return new NewCookie.Builder(NOMBRE)
                .value(valor)
                .path("/")
                .httpOnly(true)                       // el JavaScript de la página no la puede leer
                .secure(segura)                       // solo por HTTPS (salvo en dev)
                .sameSite(NewCookie.SameSite.STRICT)  // mitiga CSRF
                .maxAge(maxAge)
                .build();
    }
}
