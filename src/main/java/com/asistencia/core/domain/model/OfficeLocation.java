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

    /** Radio medio de la Tierra (metros), el que se usa con Haversine. */
    private static final double RADIO_TIERRA_M = 6_371_008.8;

    /** Distancia en metros desde la oficina hasta un punto, por la fórmula de Haversine. */
    public int distanciaA(double lat, double lng) {
        double dLat = Math.toRadians(lat - latitud);
        double dLng = Math.toRadians(lng - longitud);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(latitud)) * Math.cos(Math.toRadians(lat)) * Math.pow(Math.sin(dLng / 2), 2);
        return (int) Math.round(2 * RADIO_TIERRA_M * Math.asin(Math.min(1, Math.sqrt(a))));
    }

    /**
     * Ubica una lectura del GPS respecto de la oficina. Sin coordenadas, fuera de zona.
     * El borde cuenta como dentro ({@code distancia ≤ radio}).
     */
    public PunchLocation ubicar(Double lat, Double lng, Integer precisionM) {
        if (lat == null || lng == null) {
            return PunchLocation.desconocida();
        }
        boolean valida = lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180 && !lat.isNaN() && !lng.isNaN()
                && (precisionM == null || precisionM >= 0);
        if (!valida) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        int distancia = distanciaA(lat, lng);
        return new PunchLocation(lat, lng, precisionM, distancia, distancia > radioMetros);
    }
}
