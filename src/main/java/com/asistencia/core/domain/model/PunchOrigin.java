package com.asistencia.core.domain.model;

/** Desde dónde se registró la marcación. */
public enum PunchOrigin {
    /** La tablet de la entrada escaneó el QR del celular. */
    TABLET,
    /** El celular registrado escaneó el QR de la PC del empleado (modo escritorio). */
    DESK
}
