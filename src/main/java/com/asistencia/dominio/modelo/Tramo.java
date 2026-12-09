package com.asistencia.dominio.modelo;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Una ENTRADA y su SALIDA. Sin SALIDA, el tramo está abierto: en curso u olvidado. */
public record Tramo(Instant entrada, Instant salida) {

    public static Tramo abierto(Instant entrada) {
        return new Tramo(entrada, null);
    }

    public boolean estaAbierto() {
        return salida == null;
    }

    public Optional<Instant> salidaRegistrada() {
        return Optional.ofNullable(salida);
    }

    /** Un tramo abierto no suma: nunca se inventa la hora de salida. */
    public Duration duracion() {
        return estaAbierto() ? Duration.ZERO : Duration.between(entrada, salida);
    }
}
