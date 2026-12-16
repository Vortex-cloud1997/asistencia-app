package com.asistencia.core.domain.model;

/** Qué hacer cuando alguien marca desde el celular lejos de las sedes o sin ubicación. */
public enum OutOfZonePolicy {
    /** Se registra con la marca «fuera de zona» y el celular muestra un aviso (por defecto). */
    REGISTRAR,
    /** No se registra: 403 {@code FUERA_DE_ZONA}. */
    RECHAZAR
}
