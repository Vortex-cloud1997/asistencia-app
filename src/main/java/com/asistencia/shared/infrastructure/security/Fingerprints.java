package com.asistencia.shared.infrastructure.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Huella SHA-256 para secretos aleatorios largos (tokens de sesión, llaves de equipo). Como ya son
 * aleatorios, no necesitan un hash lento: la huella permite buscarlos en la base sin guardarlos.
 */
public final class Fingerprints {

    private Fingerprints() {
    }

    /** SHA-256 en hexadecimal (64 caracteres). Un valor nulo se trata como vacío. */
    public static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM siempre trae SHA-256", e);
        }
    }
}
