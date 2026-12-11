package com.asistencia.core.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static com.asistencia.core.domain.model.PunchType.ENTRADA;
import static com.asistencia.core.domain.model.PunchType.SALIDA;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** La regla de alternancia, sin base de datos ni servidor. */
class LastPunchTest {

    private static final Duration MAXIMA = Duration.ofHours(16);
    private static final Instant MARTES_22H = Instant.parse("2026-12-09T03:00:00Z");   // 22:00 en Guayaquil

    @Test
    void unaEntradaRecienteSeCierraConSalidaAunqueHayaPasadoLaMedianoche() {
        LastPunch entrada = new LastPunch(ENTRADA, MARTES_22H);
        assertEquals(SALIDA, entrada.siguiente(MARTES_22H.plus(Duration.ofHours(8)), MAXIMA));
    }

    @Test
    void despuesDeUnaSalidaVieneUnaEntrada() {
        LastPunch salida = new LastPunch(SALIDA, MARTES_22H);
        assertEquals(ENTRADA, salida.siguiente(MARTES_22H.plus(Duration.ofHours(1)), MAXIMA));
    }

    @Test
    void unaEntradaOlvidadaNoInvierteElDiaSiguiente() {
        LastPunch entrada = new LastPunch(ENTRADA, MARTES_22H);
        assertEquals(ENTRADA, entrada.siguiente(MARTES_22H.plus(Duration.ofHours(24)), MAXIMA));
    }

    @Test
    void justoEnElLimiteCuentaComoOlvido() {
        LastPunch entrada = new LastPunch(ENTRADA, MARTES_22H);
        assertEquals(SALIDA, entrada.siguiente(MARTES_22H.plus(MAXIMA).minusSeconds(1), MAXIMA));
        assertEquals(ENTRADA, entrada.siguiente(MARTES_22H.plus(MAXIMA), MAXIMA));
    }
}
