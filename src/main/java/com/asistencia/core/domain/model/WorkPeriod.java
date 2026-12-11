package com.asistencia.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Una ENTRADA y su SALIDA. Sin SALIDA, el tramo está abierto: en curso u olvidado. */
public record WorkPeriod(Instant entrada, Instant salida) {

    public static WorkPeriod abierto(Instant entrada) {
        return new WorkPeriod(entrada, null);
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
