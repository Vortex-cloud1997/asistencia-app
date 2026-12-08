package com.asistencia;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Singleton;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Reemplaza al reloj del sistema en las pruebas: permite adelantar el tiempo sin esperar. */
@Alternative
@Priority(1)
@Singleton
public class RelojDePrueba extends Clock {

    private volatile Duration adelanto = Duration.ZERO;

    public void adelantar(Duration tiempo) {
        adelanto = adelanto.plus(tiempo);
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(adelanto);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }
}
