package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

/**
 * Una sede de la empresa (oficina sur, oficina este…). Cada empleado y cada tablet pertenecen a una.
 *
 * @param ubicacion dónde está y su radio; null si la sede solo tiene tablets (el modo escritorio la necesita)
 * @param principal la primera de la empresa: no se desactiva y es la sede por defecto
 */
public record OfficeSite(Long id, Long companyId, String nombre, OfficeLocation ubicacion, boolean principal,
                         boolean activa) {

    public static final String NOMBRE_PRINCIPAL = "Oficina principal";

    public OfficeSite {
        if (nombre == null || nombre.isBlank() || nombre.strip().length() > 80 || (principal && !activa)) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        nombre = nombre.strip();
    }

    /** La sede con la que nace cada empresa, sin ubicación. */
    public static OfficeSite principalDe(Long companyId) {
        return new OfficeSite(null, companyId, NOMBRE_PRINCIPAL, null, true, true);
    }

    public static OfficeSite nueva(Long companyId, String nombre, OfficeLocation ubicacion) {
        return new OfficeSite(null, companyId, nombre, ubicacion, false, true);
    }

    public OfficeSite conUbicacion(OfficeLocation nueva) {
        return new OfficeSite(id, companyId, nombre, nueva, principal, activa);
    }

    public boolean tieneUbicacion() {
        return ubicacion != null;
    }
}
