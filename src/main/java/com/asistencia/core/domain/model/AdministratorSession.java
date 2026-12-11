package com.asistencia.core.domain.model;

import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;

import java.time.Duration;
import java.time.Instant;

/** Sesión del panel en el servidor: la cookie solo lleva un valor aleatorio; aquí queda su hash. */
public class AdministratorSession {

    public enum RevokeReason { LOGOUT, PASSWORD_RESET, DEACTIVATED }

    private final Long id;
    private final Long administratorId;
    private final String tokenHash;
    private final Instant creadaEn;
    private Instant ultimaActividad;
    private Instant revocadaEn;
    private RevokeReason motivoRevocacion;

    public AdministratorSession(Long id, Long administratorId, String tokenHash, Instant creadaEn,
                                Instant ultimaActividad, Instant revocadaEn, RevokeReason motivoRevocacion) {
        this.id = id;
        this.administratorId = administratorId;
        this.tokenHash = tokenHash;
        this.creadaEn = creadaEn;
        this.ultimaActividad = ultimaActividad;
        this.revocadaEn = revocadaEn;
        this.motivoRevocacion = motivoRevocacion;
    }

    public static AdministratorSession abrir(Long administratorId, String tokenHash, Instant ahora) {
        return new AdministratorSession(null, administratorId, tokenHash, ahora, ahora, null, null);
    }

    public void exigirUsable(Instant ahora, Duration inactividad) {
        if (revocadaEn != null) {
            throw new AttendanceException(Reason.SESION_REVOCADA);
        }
        if (!ahora.isBefore(ultimaActividad.plus(inactividad))) {
            throw new AttendanceException(Reason.SESION_VENCIDA);
        }
    }

    /** Registra actividad como mucho una vez por {@code cada}. Devuelve true si cambió. */
    public boolean registrarActividad(Instant ahora, Duration cada) {
        if (ahora.isBefore(ultimaActividad.plus(cada))) {
            return false;
        }
        ultimaActividad = ahora;
        return true;
    }

    public void revocar(Instant ahora, RevokeReason motivo) {
        if (revocadaEn == null) {
            revocadaEn = ahora;
            motivoRevocacion = motivo;
        }
    }

    public Long id() { return id; }
    public Long administratorId() { return administratorId; }
    public String tokenHash() { return tokenHash; }
    public Instant creadaEn() { return creadaEn; }
    public Instant ultimaActividad() { return ultimaActividad; }
    public Instant revocadaEn() { return revocadaEn; }
    public RevokeReason motivoRevocacion() { return motivoRevocacion; }
}
