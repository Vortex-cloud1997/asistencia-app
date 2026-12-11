package com.asistencia.mode.tablet.domain.error;

import com.asistencia.shared.domain.error.ErrorCategory;
import com.asistencia.shared.domain.error.ErrorCode;

/** Rechazos propios del modo tablet. */
public enum TabletError implements ErrorCode {

    EQUIPO_NO_AUTORIZADO(ErrorCategory.UNAUTHENTICATED, "Este equipo no está registrado."),
    EQUIPO_NO_ENCONTRADO(ErrorCategory.NOT_FOUND, "Equipo no encontrado."),
    FUERA_DE_RED(ErrorCategory.FORBIDDEN, "El celular y la tablet no están en la misma red.");

    private final ErrorCategory category;
    private final String message;

    TabletError(ErrorCategory category, String message) {
        this.category = category;
        this.message = message;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }

    @Override
    public String message() {
        return message;
    }
}
