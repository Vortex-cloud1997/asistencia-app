package com.asistencia.core.domain.model;

/**
 * Cómo marcan los empleados de una empresa. El núcleo solo guarda cuál es; lo propio de cada modo vive
 * en {@code mode.tablet} y {@code mode.desk}.
 */
public enum PunchMode {
    /** El celular muestra el QR y una tablet en la entrada lo valida contra la red de la empresa. */
    TABLET,
    /** La PC de cada empleado muestra el QR y su celular registrado lo escanea, con ubicación y foto. */
    DESK
}
