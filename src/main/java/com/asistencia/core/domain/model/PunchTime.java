package com.asistencia.core.domain.model;

import java.time.Instant;

/** Lo mínimo de una marcación para armar jornadas: qué fue y cuándo. */
public record PunchTime(PunchType tipo, Instant momento) {
}
