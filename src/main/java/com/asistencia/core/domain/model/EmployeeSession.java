package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.Duration;
import java.time.Instant;

/** Sesión del empleado guardada en el servidor. En la base solo está el hash del valor de la cookie. */
public class EmployeeSession {

    public enum RevokeReason { LOGOUT, REPLACED, ADMIN, PIN_CHANGED }

    /** Desde dónde se abrió: cada canal tiene su propia sesión activa, su cookie y su vencimiento. */
    public enum Channel {
        /** El celular del empleado (la app MarcaQR). */
        MOBILE,
        /** La web de la PC en el modo escritorio. */
        DESK
    }

    private final Long id;
    private final Long companyId;
    private final Long employeeId;
    private final Channel channel;
    private final String tokenHash;
    private final Instant createdAt;
    private Instant lastActivityAt;
    private Instant revokedAt;
    private RevokeReason revokeReason;

    public EmployeeSession(Long id, Long companyId, Long employeeId, Channel channel, String tokenHash,
                           Instant createdAt, Instant lastActivityAt, Instant revokedAt, RevokeReason revokeReason) {
        this.id = id;
        this.companyId = companyId;
        this.employeeId = employeeId;
        this.channel = channel;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.lastActivityAt = lastActivityAt;
        this.revokedAt = revokedAt;
        this.revokeReason = revokeReason;
    }

    public static EmployeeSession open(Long companyId, Long employeeId, Channel channel, String tokenHash, Instant now) {
        return new EmployeeSession(null, companyId, employeeId, channel, tokenHash, now, now, null, null);
    }

    /** Una sesión de la PC no sirve en los endpoints del celular, ni al revés: se trata como inexistente. */
    public void ensureChannel(Channel expected) {
        if (channel != expected) {
            throw new DomainException(CoreError.SESION_INVALIDA);
        }
    }

    public boolean isUsable(Instant now, Duration inactivityLimit) {
        return revokedAt == null && now.isBefore(lastActivityAt.plus(inactivityLimit));
    }

    /** Una sesión vencida no se renueva: hay que ingresar de nuevo. */
    public void ensureUsable(Instant now, Duration inactivityLimit) {
        if (revokedAt != null) {
            throw new DomainException(revokeReason == RevokeReason.REPLACED
                    ? CoreError.SESION_REEMPLAZADA : CoreError.SESION_REVOCADA);
        }
        if (!now.isBefore(lastActivityAt.plus(inactivityLimit))) {
            throw new DomainException(CoreError.SESION_VENCIDA);
        }
    }

    /** Registra actividad como mucho una vez por {@code renewEvery}. Devuelve true si cambió. */
    public boolean touch(Instant now, Duration renewEvery) {
        if (now.isBefore(lastActivityAt.plus(renewEvery))) {
            return false;
        }
        lastActivityAt = now;
        return true;
    }

    public void revoke(Instant now, RevokeReason reason) {
        if (revokedAt == null) {
            revokedAt = now;
            revokeReason = reason;
        }
    }

    public Long id() { return id; }
    public Long companyId() { return companyId; }
    public Long employeeId() { return employeeId; }
    public Channel channel() { return channel; }
    public String tokenHash() { return tokenHash; }
    public Instant createdAt() { return createdAt; }
    public Instant lastActivityAt() { return lastActivityAt; }
    public Instant revokedAt() { return revokedAt; }
    public RevokeReason revokeReason() { return revokeReason; }
}
