package com.asistencia.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Tramos de trabajo separados por pausas cortas (almuerzo). Pertenece al día de su primera ENTRADA,
 * aunque termine después de medianoche.
 */
public record Workday(LocalDate fecha, List<WorkPeriod> tramos) {

    public Workday {
        if (tramos.isEmpty()) {
            throw new IllegalArgumentException("Una jornada tiene al menos un tramo");
        }
        tramos = List.copyOf(tramos);
    }

    public Instant primeraEntrada() {
        return tramos.getFirst().entrada();
    }

    public Optional<Instant> ultimaSalida() {
        return tramos.getLast().salidaRegistrada();
    }

    /** Incompleta = su último tramo no tiene SALIDA (en curso o salida olvidada). */
    public boolean estaCompleta() {
        return !tramos.getLast().estaAbierto();
    }

    public Duration trabajado() {
        return tramos.stream().map(WorkPeriod::duracion).reduce(Duration.ZERO, Duration::plus);
    }
}
