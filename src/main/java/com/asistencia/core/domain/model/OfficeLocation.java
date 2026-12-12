package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

/**
 * Dónde está la oficina y qué tan lejos se puede marcar (modo escritorio).
 *
 * @param radioMetros distancia máxima, en metros, para que una marcación cuente como «en zona».
 *                    Dentro de edificios el GPS puede fallar por decenas de metros: conviene 100 m o más.
 */
public record OfficeLocation(double latitud, double longitud, int radioMetros) {

    /** Mismo límite que la columna; un radio de más de 50 km ya no dice nada de la oficina. */
    public static final int RADIO_MAXIMO_METROS = 50_000;

    public OfficeLocation {
        boolean valida = latitud >= -90 && latitud <= 90 && longitud >= -180 && longitud <= 180
                && radioMetros > 0 && radioMetros <= RADIO_MAXIMO_METROS;
        if (!valida || Double.isNaN(latitud) || Double.isNaN(longitud)) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
    }
}
