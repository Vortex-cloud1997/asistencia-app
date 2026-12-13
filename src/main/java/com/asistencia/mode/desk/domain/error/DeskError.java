package com.asistencia.mode.desk.domain.error;

import com.asistencia.shared.domain.error.ErrorCategory;
import com.asistencia.shared.domain.error.ErrorCode;

/** Rechazos propios del modo escritorio. */
public enum DeskError implements ErrorCode {

    /** La empresa volvió al modo tablet con la PC abierta: la PC ya no entrega QR. */
    EMPRESA_EN_MODO_TABLET(ErrorCategory.FORBIDDEN, "Tu empresa marca con la tablet de la entrada."),

    /** El empleado ya tiene otro celular registrado (o este perdió su cookie). Soporte lo libera desde el panel. */
    DISPOSITIVO_NO_REGISTRADO(ErrorCategory.FORBIDDEN,
            "Este celular no está registrado. Pide a soporte que libere tu celular anterior."),

    /** El celular escaneó el QR de la PC de otra persona. El token no se gasta. */
    TOKEN_DE_OTRO_EMPLEADO(ErrorCategory.UNPROCESSABLE, "Este código es de la PC de otra persona. Escanea el de tu PC."),

    /** Lejos de la oficina o sin ubicación, con {@code asistencia.ubicacion.fuera-de-zona=RECHAZAR}. */
    FUERA_DE_ZONA(ErrorCategory.FORBIDDEN,
            "Estás fuera de la oficina (o no se pudo obtener tu ubicación). Acércate y vuelve a intentar.");

    private final ErrorCategory category;
    private final String message;

    DeskError(ErrorCategory category, String message) {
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
