package com.asistencia.core.domain.model;

/**
 * Dónde estaba el celular al marcar (modo escritorio). Sin ubicación (permiso negado o GPS sin señal),
 * latitud, longitud y precisión son null y la marcación cuenta como fuera de zona.
 *
 * @param precisionM  lo que el GPS dice que puede errar, en metros. Solo se guarda: decide la distancia
 * @param distanciaM  distancia a la oficina, en metros (null sin ubicación)
 */
public record PunchLocation(Double latitud, Double longitud, Integer precisionM, Integer distanciaM,
                            boolean fueraDeZona) {

    /** Sin ubicación: fuera de zona. */
    public static PunchLocation desconocida() {
        return new PunchLocation(null, null, null, null, true);
    }
}
