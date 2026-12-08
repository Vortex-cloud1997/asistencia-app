package com.asistencia.aplicacion.puerto.entrada;

import java.time.Instant;
import java.util.UUID;

public interface GenerarTokenCasoDeUso {

    TokenEmitido generar(String tokenSesion, String ipOrigen);

    /** Aviso para el empleado; la decisión final se toma al validar. */
    enum EstadoRed {
        /** La IP coincide con el último latido de un equipo. */
        EN_RED,
        /** Hay latido reciente y la IP no coincide: no se emite token. */
        FUERA_DE_RED,
        /** Sin latido reciente: se emite el token y decide la validación. */
        SIN_REFERENCIA
    }

    /**
     * {@code token} y {@code expiraEn} son null si el estado es FUERA_DE_RED.
     * {@code renovarEnSegundos} es relativo: el celular no depende de su propio reloj.
     */
    record TokenEmitido(UUID token, Instant expiraEn, EstadoRed estadoRed, long renovarEnSegundos) {
    }
}
