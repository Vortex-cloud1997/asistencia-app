package com.asistencia.dominio.modelo;

import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;

import java.time.Duration;
import java.time.Instant;

/** Tipo y hora de la última marcación de un empleado. */
public record UltimaMarcacion(TipoMarcacion tipo, Instant fechaHora) {

    /** Evita, por ejemplo, una SALIDA accidental si el celular queda frente a la cámara. */
    public void exigirIntervalo(Instant momento, Duration intervaloMinimo) {
        Instant permitidaDesde = fechaHora.plus(intervaloMinimo);
        if (momento.isBefore(permitidaDesde)) {
            throw new AsistenciaException(Motivo.MARCACION_MUY_SEGUIDA);
        }
    }
}
