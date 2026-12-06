package com.asistencia.dominio.modelo;

import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;

import java.time.Duration;
import java.time.Instant;

/**
 * Lo mínimo que hace falta saber de la marcación más reciente de un empleado:
 * su tipo (para alternar ENTRADA/SALIDA) y su hora (para el intervalo mínimo).
 * Sin la foto: no hace falta traerla para decidir.
 */
public record UltimaMarcacion(TipoMarcacion tipo, Instant fechaHora) {

    /**
     * Rechaza una marcación nueva si no ha pasado el intervalo mínimo desde esta.
     * Evita, por ejemplo, una SALIDA accidental segundos después de la ENTRADA
     * cuando el celular queda frente a la cámara y el QR se renueva.
     */
    public void exigirIntervalo(Instant momento, Duration intervaloMinimo) {
        Instant permitidaDesde = fechaHora.plus(intervaloMinimo);
        if (momento.isBefore(permitidaDesde)) {
            throw new AsistenciaException(Motivo.MARCACION_MUY_SEGUIDA);
        }
    }
}
