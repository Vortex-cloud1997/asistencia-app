package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.infraestructura.configuracion.AsistenciaConfig;
import jakarta.enterprise.context.ApplicationScoped;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

/**
 * Compara la llave recibida con la huella configurada. Es un bean propio (con proxy) para que la
 * configuración se lea en tiempo de ejecución y no al construir el filtro.
 */
@ApplicationScoped
public class OperatorKeyVerifier {

    private final Optional<String> expectedHash;
    private final ProtectorDeSecretos secrets;

    public OperatorKeyVerifier(AsistenciaConfig config, ProtectorDeSecretos secrets) {
        this.expectedHash = config.operator().keyHash().map(String::strip).filter(h -> !h.isEmpty());
        this.secrets = secrets;
    }

    /** Sin huella configurada ninguna llave es válida: olvidarla nunca deja la puerta abierta. */
    public boolean isValid(String key) {
        return key != null && expectedHash.map(expected -> sameHash(expected, secrets.huellaDeLlave(key))).orElse(false);
    }

    /** Comparación en tiempo constante: no revela cuántos caracteres coinciden. */
    private static boolean sameHash(String expected, String received) {
        return MessageDigest.isEqual(expected.toLowerCase().getBytes(StandardCharsets.US_ASCII),
                received.getBytes(StandardCharsets.US_ASCII));
    }
}
