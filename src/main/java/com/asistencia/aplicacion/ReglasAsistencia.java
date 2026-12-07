package com.asistencia.aplicacion;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Parámetros de negocio configurables.
 *
 * @param validarRed false desactiva la comparación de IPs (modo demo)
 * @param intervaloMinimoMarcacion tiempo mínimo entre dos marcaciones del mismo empleado
 */
public record ReglasAsistencia(Duration vigenciaToken, Duration ventanaLatido,
                               ZoneId zonaHoraria, boolean validarRed,
                               Duration intervaloMinimoMarcacion) {

    /** Los días se calculan en la zona horaria de la empresa, no en UTC. */
    public Instant inicioDe(LocalDate dia) {
        return dia.atStartOfDay(zonaHoraria).toInstant();
    }

    public Instant finDe(LocalDate dia) {
        return inicioDe(dia.plusDays(1));
    }

    public LocalDate diaDe(Instant instante) {
        return LocalDate.ofInstant(instante, zonaHoraria);
    }
}
