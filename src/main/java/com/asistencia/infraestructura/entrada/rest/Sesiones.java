package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.infraestructura.configuracion.AsistenciaConfig;
import jakarta.enterprise.context.ApplicationScoped;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;
import java.util.Optional;

/**
 * La "pulsera" del empleado: "empleadoId.venceEpoch.firma".
 * La firma es un HMAC-SHA256 con un secreto que solo conoce el servidor:
 * si alguien cambia el id o la fecha, la firma ya no coincide.
 */
@ApplicationScoped
public class Sesiones {

    public static final String COOKIE = "sesion";

    private final AsistenciaConfig.Sesion config;
    private final Clock reloj;

    public Sesiones(AsistenciaConfig config, Clock reloj) {
        this.config = config.sesion();
        this.reloj = reloj;
    }

    public String crear(Long empleadoId) {
        long vence = reloj.instant().plus(config.duracion()).getEpochSecond();
        String datos = empleadoId + "." + vence;
        return datos + "." + firmar(datos);
    }

    /** Devuelve el id del empleado si la cookie es auténtica y no venció. */
    public Optional<Long> leer(String valor) {
        if (valor == null) {
            return Optional.empty();
        }
        String[] partes = valor.split("\\.");
        if (partes.length != 3) {
            return Optional.empty();
        }
        String datos = partes[0] + "." + partes[1];
        // Comparación en tiempo constante: no deja adivinar la firma midiendo cuánto tarda
        boolean firmaValida = MessageDigest.isEqual(
                firmar(datos).getBytes(StandardCharsets.US_ASCII),
                partes[2].getBytes(StandardCharsets.US_ASCII));
        try {
            if (!firmaValida || Long.parseLong(partes[1]) < reloj.instant().getEpochSecond()) {
                return Optional.empty();
            }
            return Optional.of(Long.parseLong(partes[0]));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    public long segundosDeVida() {
        return config.duracion().toSeconds();
    }

    public boolean cookieSegura() {
        return config.cookieSegura();
    }

    private String firmar(String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(config.secreto().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("La JVM siempre trae HmacSHA256", e);
        }
    }
}
