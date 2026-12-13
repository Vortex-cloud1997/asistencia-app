package com.asistencia.shared.infrastructure.rest;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Base64;

/** La foto de una marcación llega como JPEG en base64. La usan la tablet y el celular (modo escritorio). */
public final class PhotoPayload {

    /** Normalmente pesa ~30 KB. */
    public static final int MAXIMO_BYTES = 200 * 1024;

    private PhotoPayload() {
    }

    /**
     * @return los bytes, o null si no vino (la cámara pudo fallar: se acepta sin foto)
     * @throws WebApplicationException 400 {@code FOTO_INVALIDA} o 413 {@code FOTO_MUY_GRANDE}
     */
    public static byte[] decode(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        byte[] foto;
        try {
            foto = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw error(400, "FOTO_INVALIDA", "La foto no es base64 válido.");
        }
        if (foto.length > MAXIMO_BYTES) {
            throw error(413, "FOTO_MUY_GRANDE", "La foto supera 200 KB.");
        }
        return foto;
    }

    private static WebApplicationException error(int estado, String motivo, String mensaje) {
        return new WebApplicationException(Response.status(estado).type(MediaType.APPLICATION_JSON)
                .entity(new ApiError(motivo, mensaje)).build());
    }
}
