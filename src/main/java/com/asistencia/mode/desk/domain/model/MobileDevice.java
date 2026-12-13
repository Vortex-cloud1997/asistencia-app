package com.asistencia.mode.desk.domain.model;

import java.time.Instant;

/**
 * El celular registrado de un empleado en el modo escritorio. Del secreto solo se guarda la huella.
 * Liberado ({@code revokedAt}) ya no sirve: el próximo celular que ingrese queda registrado.
 */
public record MobileDevice(Long id, Long companyId, Long employeeId, String secretHash, Instant registeredAt,
                           Instant revokedAt) {

    public static MobileDevice register(Long companyId, Long employeeId, String secretHash, Instant now) {
        return new MobileDevice(null, companyId, employeeId, secretHash, now, null);
    }

    public boolean matches(String otherHash) {
        return secretHash.equals(otherHash);
    }
}
