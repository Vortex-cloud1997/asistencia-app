package com.asistencia.core.application;

import java.time.Duration;
import java.util.Optional;

/**
 * Reglas del panel de administración.
 *
 * @param urlPublica base para armar los enlaces de acceso (p. ej. https://dominio/asistencia). Sin ella,
 *                   el enlace sale relativo y el operador le antepone la dirección.
 */
public record AdminRules(Duration inactividad, Duration renovarCada, Duration validezEnlace,
                         Optional<String> urlPublica) {

    public String enlaceDeAcceso(String token) {
        String base = urlPublica.map(u -> u.endsWith("/") ? u : u + "/").orElse("");
        return base + "activar.html#" + token;   // tras "#": el navegador no lo envía al servidor ni queda en logs
    }
}
