package com.asistencia.core.application;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Parámetros de negocio configurables.
 *
 * @param validarRed false desactiva la comparación de IPs (modo demo)
 * @param intervaloMinimoMarcacion tiempo mínimo entre dos marcaciones del mismo empleado
 * @param renovacionQr cada cuánto el celular pide un QR nuevo (lo indica el servidor)
 * @param renovacionFueraDeRed cada cuánto revisa de nuevo cuando está fuera de la red
 */
public record AttendanceRules(Duration vigenciaToken, Duration ventanaLatido,
                               ZoneId zonaHoraria, boolean validarRed,
                               Duration intervaloMinimoMarcacion, Duration duracionMaximaJornada,
                               Duration pausaMaximaJornada, Duration renovacionQr, Duration renovacionFueraDeRed) {

    /** Margen mínimo entre la renovación y el vencimiento: cubre la lectura y la red. */
    private static final Duration MARGEN_QR = Duration.ofSeconds(5);

    public AttendanceRules {
        if (vigenciaToken.compareTo(renovacionQr.plus(MARGEN_QR)) < 0) {
            throw new IllegalArgumentException("asistencia.vigencia-token debe superar a asistencia.renovacion-qr "
                    + "en al menos " + MARGEN_QR.toSeconds() + " s");
        }
        if (duracionMaximaJornada.compareTo(intervaloMinimoMarcacion) <= 0) {
            throw new IllegalArgumentException(
                    "asistencia.duracion-maxima-jornada debe superar a asistencia.intervalo-minimo-marcacion");
        }
        if (pausaMaximaJornada.compareTo(duracionMaximaJornada) >= 0) {
            throw new IllegalArgumentException(
                    "asistencia.pausa-maxima-jornada debe ser menor que asistencia.duracion-maxima-jornada");
        }
    }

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
