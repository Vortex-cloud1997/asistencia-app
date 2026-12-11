package com.asistencia.shared.infrastructure.security;

import java.security.SecureRandom;
import java.util.Base64;

/** Secretos aleatorios con un generador criptográfico. */
public final class RandomSecrets {

    private static final SecureRandom RANDOM = new SecureRandom();

    private RandomSecrets() {
    }

    /** {@code bytes} aleatorios en Base64 apto para URL, sin relleno (32 bytes = 43 caracteres). */
    public static String urlSafeToken(int bytes) {
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer);
    }

    /** Cadena de {@code length} dígitos, con ceros a la izquierda (p. ej. "0427"). */
    public static String digits(int length) {
        StringBuilder result = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            result.append(RANDOM.nextInt(10));
        }
        return result.toString();
    }
}
