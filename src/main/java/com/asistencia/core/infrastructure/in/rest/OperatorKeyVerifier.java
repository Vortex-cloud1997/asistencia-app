package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.shared.infrastructure.security.Fingerprints;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/**
 * Compara la llave recibida con la huella configurada. Es un bean propio (con proxy) para que la
 * configuración se lea en tiempo de ejecución y no al construir el filtro.
 */
@ApplicationScoped
public class OperatorKeyVerifier {

    private final Optional<String> expectedHash;
    private final SecretProtector secrets;

    public OperatorKeyVerifier(AttendanceConfig config, SecretProtector secrets) {
        this.expectedHash = config.operator().keyHash().map(String::strip).filter(h -> !h.isEmpty());
        this.secrets = secrets;
    }

    /** Sin huella configurada ninguna llave es válida: olvidarla nunca deja la puerta abierta. */
    public boolean isValid(String key) {
        return key != null
                && expectedHash.map(expected -> Fingerprints.sameHex(expected, secrets.huellaDeLlave(key))).orElse(false);
    }
}
