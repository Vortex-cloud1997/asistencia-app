package com.asistencia.core.domain.model;

import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;

import java.time.Duration;
import java.time.Instant;

/** Enlace de un solo uso para activar la cuenta o restablecer la contraseña. Solo se guarda el hash del token. */
public class AccessLink {

    public enum Purpose { ACTIVATE, RESET }

    private final Long id;
    private final Long administratorId;
    private final String tokenHash;
    private final Purpose proposito;
    private final Instant creadoEn;
    private final Instant venceEn;
    private Instant usadoEn;

    public AccessLink(Long id, Long administratorId, String tokenHash, Purpose proposito, Instant creadoEn,
                      Instant venceEn, Instant usadoEn) {
        this.id = id;
        this.administratorId = administratorId;
        this.tokenHash = tokenHash;
        this.proposito = proposito;
        this.creadoEn = creadoEn;
        this.venceEn = venceEn;
        this.usadoEn = usadoEn;
    }

    public static AccessLink emitir(Long administratorId, String tokenHash, Purpose proposito, Instant ahora,
                                    Duration validez) {
        return new AccessLink(null, administratorId, tokenHash, proposito, ahora, ahora.plus(validez), null);
    }

    /** Usado o vencido da el mismo error: no se revela cuál de los dos. */
    public void usar(Instant ahora) {
        if (usadoEn != null || !ahora.isBefore(venceEn)) {
            throw new AttendanceException(Reason.ENLACE_NO_VALIDO);
        }
        usadoEn = ahora;
    }

    public Long id() { return id; }
    public Long administratorId() { return administratorId; }
    public String tokenHash() { return tokenHash; }
    public Purpose proposito() { return proposito; }
    public Instant creadoEn() { return creadoEn; }
    public Instant venceEn() { return venceEn; }
    public Instant usadoEn() { return usadoEn; }
}
