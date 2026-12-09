package com.asistencia.dominio.modelo;

import java.time.Instant;

/** Lo mínimo de una marcación para armar jornadas: qué fue y cuándo. */
public record Marca(TipoMarcacion tipo, Instant momento) {
}
