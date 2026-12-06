package com.asistencia.aplicacion;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Parámetros de negocio que pueden cambiar sin tocar código.
 * La infraestructura los lee de la configuración y los entrega a los servicios.
 *
 * @param validarRed false = modo demo: no compara IPs (para mostrar el prototipo en cualquier red)
 * @param intervaloMinimoMarcacion tiempo mínimo entre dos marcaciones del mismo empleado
 */
public record ReglasAsistencia(Duration vigenciaToken, Duration ventanaLatido,
                               ZoneId zonaHoraria, boolean validarRed,
                               Duration intervaloMinimoMarcacion) {

    /** El día empieza a medianoche en la hora de la empresa, no en UTC. */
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
