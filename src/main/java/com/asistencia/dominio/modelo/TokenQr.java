package com.asistencia.dominio.modelo;

import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Token de un solo uso y vida corta. Guarda la IP de origen para compararla al validar. */
public class TokenQr {

    private final UUID valor;
    private final Long empleadoId;
    private final Long companyId;
    private final Long sessionId;
    private final String ipOrigen;
    private final Instant creadoEn;
    private final Instant expiraEn;
    private Instant usadoEn;            // null = sin usar

    public TokenQr(UUID valor, Long empleadoId, Long companyId, Long sessionId, String ipOrigen,
                   Instant creadoEn, Instant expiraEn, Instant usadoEn) {
        this.valor = valor;
        this.empleadoId = empleadoId;
        this.companyId = companyId;
        this.sessionId = sessionId;
        this.ipOrigen = ipOrigen;
        this.creadoEn = creadoEn;
        this.expiraEn = expiraEn;
        this.usadoEn = usadoEn;
    }

    public static TokenQr emitir(Long empleadoId, Long companyId, Long sessionId, String ipOrigen,
                                 Instant ahora, Duration vigencia) {
        return new TokenQr(UUID.randomUUID(), empleadoId, companyId, sessionId, ipOrigen,
                ahora, ahora.plus(vigencia), null);
    }

    /** Un token de otra empresa se trata como inexistente: no se revela que existe. */
    public void exigirEmpresa(Long companyIdEquipo) {
        if (!companyId.equals(companyIdEquipo)) {
            throw new AsistenciaException(Motivo.TOKEN_NO_EXISTE);
        }
    }

    /** Falla si ya se usó o si venció. */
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
    public Long companyId() { return companyId; }
    public Long sessionId() { return sessionId; }
    public String ipOrigen() { return ipOrigen; }
    public Instant creadoEn() { return creadoEn; }
    public Instant expiraEn() { return expiraEn; }
    public Instant usadoEn() { return usadoEn; }
}
