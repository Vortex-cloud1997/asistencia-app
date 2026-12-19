package com.asistencia.core.domain.model;

/** Desde dónde se registró la marcación. */
public enum PunchOrigin {
    /** La tablet de la entrada escaneó el QR del celular. */
    TABLET,
    /** El celular registrado escaneó el QR de la PC del empleado (modo escritorio). */
    DESK,
    /** Desde la app, sin QR: quien marca con tablet, en un día de teletrabajo (foto y ubicación). */
    REMOTE,
    /** La agregó la ADMIN al corregir (olvidó marcar): vale como una real, pero se ve distinta. */
    MANUAL
}
