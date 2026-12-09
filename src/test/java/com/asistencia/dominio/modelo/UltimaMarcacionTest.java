package com.asistencia.dominio.modelo;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static com.asistencia.dominio.modelo.TipoMarcacion.ENTRADA;
import static com.asistencia.dominio.modelo.TipoMarcacion.SALIDA;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** La regla de alternancia, sin base de datos ni servidor. */
class UltimaMarcacionTest {

    private static final Duration MAXIMA = Duration.ofHours(16);
    private static final Instant MARTES_22H = Instant.parse("2026-12-09T03:00:00Z");   // 22:00 en Guayaquil

    @Test
    void unaEntradaRecienteSeCierraConSalidaAunqueHayaPasadoLaMedianoche() {
        UltimaMarcacion entrada = new UltimaMarcacion(ENTRADA, MARTES_22H);
        assertEquals(SALIDA, entrada.siguiente(MARTES_22H.plus(Duration.ofHours(8)), MAXIMA));
    }

    @Test
    void despuesDeUnaSalidaVieneUnaEntrada() {
        UltimaMarcacion salida = new UltimaMarcacion(SALIDA, MARTES_22H);
        assertEquals(ENTRADA, salida.siguiente(MARTES_22H.plus(Duration.ofHours(1)), MAXIMA));
    }

    @Test
    void unaEntradaOlvidadaNoInvierteElDiaSiguiente() {
        UltimaMarcacion entrada = new UltimaMarcacion(ENTRADA, MARTES_22H);
        assertEquals(ENTRADA, entrada.siguiente(MARTES_22H.plus(Duration.ofHours(24)), MAXIMA));
    }

    @Test
    void justoEnElLimiteCuentaComoOlvido() {
        UltimaMarcacion entrada = new UltimaMarcacion(ENTRADA, MARTES_22H);
        assertEquals(SALIDA, entrada.siguiente(MARTES_22H.plus(MAXIMA).minusSeconds(1), MAXIMA));
        assertEquals(ENTRADA, entrada.siguiente(MARTES_22H.plus(MAXIMA), MAXIMA));
    }
}
