package com.asistencia.dominio.modelo;

public enum TipoMarcacion {
    ENTRADA,
    SALIDA;

    /** Sin marcación previa, ENTRADA; después se alterna. */
    public static TipoMarcacion siguienteDespuesDe(TipoMarcacion ultimaDelDia) {
        return ultimaDelDia == ENTRADA ? SALIDA : ENTRADA;
    }
}
