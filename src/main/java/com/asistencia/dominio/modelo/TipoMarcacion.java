package com.asistencia.dominio.modelo;

public enum TipoMarcacion {
    ENTRADA,
    SALIDA;

    /** Regla del día: después de una ENTRADA viene una SALIDA, y al revés. Sin marcaciones, ENTRADA. */
    public static TipoMarcacion siguienteDespuesDe(TipoMarcacion ultimaDelDia) {
        return ultimaDelDia == ENTRADA ? SALIDA : ENTRADA;
    }
}
