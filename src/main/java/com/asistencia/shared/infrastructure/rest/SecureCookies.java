package com.asistencia.shared.infrastructure.rest;

import jakarta.ws.rs.core.NewCookie;

/**
 * Cookies de sesión con las protecciones de siempre: el valor es solo un secreto aleatorio
 * (la sesión vive en el servidor), y la cookie va HttpOnly y SameSite=Strict.
 */
public final class SecureCookies {

    private SecureCookies() {
    }

    /**
     * @param secure true = solo viaja por HTTPS (false únicamente en desarrollo, con http://localhost)
     */
    public static NewCookie create(String name, String value, int maxAgeSeconds, boolean secure) {
        return new NewCookie.Builder(name)
                .value(value)
                .path("/")
                .httpOnly(true)                       // el JavaScript de la página no la puede leer
                .secure(secure)
                .sameSite(NewCookie.SameSite.STRICT)  // mitiga CSRF
                .maxAge(maxAgeSeconds)
                .build();
    }

    /** Misma cookie, vacía y con vida 0: el navegador la borra. */
    public static NewCookie delete(String name, boolean secure) {
        return create(name, "", 0, secure);
    }
}
