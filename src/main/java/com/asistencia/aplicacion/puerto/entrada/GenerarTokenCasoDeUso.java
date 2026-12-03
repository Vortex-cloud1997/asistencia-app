package com.asistencia.aplicacion.puerto.entrada;

import java.time.Instant;
import java.util.UUID;

/** Puerto de entrada: el celular pide un token nuevo para dibujar su QR. */
public interface GenerarTokenCasoDeUso {

    TokenEmitido generar(Long empleadoId, String ipOrigen);

    /**
     * Estado de la red visto desde el servidor. Es un aviso para el empleado:
     * la decisión final la toma la validación en la tablet.
     */
    enum EstadoRed {
        /** La IP coincide con la del último latido de la tablet. */
        EN_RED,
        /** Hay latido reciente y la IP no coincide: pantalla naranja, sin QR. */
        FUERA_DE_RED,
        /** No hay latido reciente (tablet apagada): se muestra el QR y decide la validación. */
        SIN_REFERENCIA
    }

    /** token y expiraEn llegan en null cuando el estado es FUERA_DE_RED. */
    record TokenEmitido(UUID token, Instant expiraEn, EstadoRed estadoRed) {
    }
}
