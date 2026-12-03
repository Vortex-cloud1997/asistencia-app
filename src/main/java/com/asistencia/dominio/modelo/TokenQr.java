package com.asistencia.dominio.modelo;

import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Lo que va dentro del QR: un valor aleatorio de un solo uso y de vida corta.
 * Guarda la IP desde donde se pidió, para compararla al validar.
 */
public class TokenQr {

    private final UUID valor;
    private final Long empleadoId;
    private final String ipOrigen;
    private final Instant creadoEn;
    private final Instant expiraEn;
    private Instant usadoEn;            // null = todavía no se usó

    public TokenQr(UUID valor, Long empleadoId, String ipOrigen,
                   Instant creadoEn, Instant expiraEn, Instant usadoEn) {
        this.valor = valor;
        this.empleadoId = empleadoId;
        this.ipOrigen = ipOrigen;
        this.creadoEn = creadoEn;
        this.expiraEn = expiraEn;
        this.usadoEn = usadoEn;
    }

    public static TokenQr emitir(Long empleadoId, String ipOrigen, Instant ahora, Duration vigencia) {
        return new TokenQr(UUID.randomUUID(), empleadoId, ipOrigen, ahora, ahora.plus(vigencia), null);
    }

    /** Lo marca como usado. Falla si ya se usó o si venció: así una captura vieja no sirve. */
    public void usar(Instant ahora) {
        if (usadoEn != null) {
            throw new AsistenciaException(Motivo.TOKEN_YA_USADO);
        }
        if (!ahora.isBefore(expiraEn)) {
            throw new AsistenciaException(Motivo.TOKEN_VENCIDO);
        }
        this.usadoEn = ahora;
    }

    public UUID valor() { return valor; }
    public Long empleadoId() { return empleadoId; }
    public String ipOrigen() { return ipOrigen; }
    public Instant creadoEn() { return creadoEn; }
    public Instant expiraEn() { return expiraEn; }
    public Instant usadoEn() { return usadoEn; }
}
