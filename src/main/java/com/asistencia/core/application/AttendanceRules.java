package com.asistencia.core.application;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Parámetros de negocio configurables.
 *
 * Las reglas propias del modo tablet (red, latido) están en {@code TabletRules}.
 *
 * Las reglas de negocio que cambia cada empresa (intervalo mínimo, jornada máxima, fuera de zona, red) están en
 * {@code CompanyRules}: se piden con {@code CompanyRulesProvider}.
 *
 * @param pausaMaximaJornada para armar jornadas (pasa a la empresa con el horario)
 * @param renovacionQr cada cuánto se pide un QR nuevo (lo indica el servidor)
 */
public record AttendanceRules(Duration vigenciaToken, ZoneId zonaHoraria, Duration pausaMaximaJornada,
                              Duration renovacionQr) {

    /** Margen mínimo entre la renovación y el vencimiento: cubre la lectura y la red. */
    private static final Duration MARGEN_QR = Duration.ofSeconds(5);

    public AttendanceRules {
        if (vigenciaToken.compareTo(renovacionQr.plus(MARGEN_QR)) < 0) {
            throw new IllegalArgumentException("asistencia.vigencia-token debe superar a asistencia.renovacion-qr "
                    + "en al menos " + MARGEN_QR.toSeconds() + " s");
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
