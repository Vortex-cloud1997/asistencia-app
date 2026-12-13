package com.asistencia.mode.desk.application;

/**
 * Reglas propias del modo escritorio.
 *
 * @param fueraDeZona qué hacer cuando el celular marca lejos de la oficina o sin ubicación
 *                    ({@code asistencia.ubicacion.fuera-de-zona})
 */
public record DeskRules(OutOfZonePolicy fueraDeZona) {

    public enum OutOfZonePolicy {
        /** Se registra con la marca «fuera de zona» y el celular muestra un aviso (por defecto). */
        REGISTRAR,
        /** No se registra: 403 {@code FUERA_DE_ZONA}. */
        RECHAZAR
    }
}
