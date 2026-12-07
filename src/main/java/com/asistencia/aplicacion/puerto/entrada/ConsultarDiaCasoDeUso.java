package com.asistencia.aplicacion.puerto.entrada;

import com.asistencia.dominio.modelo.TipoMarcacion;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Puerto de entrada: el supervisor ve las marcaciones de un día. */
public interface ConsultarDiaCasoDeUso {

    List<RegistroDelDia> consultar(LocalDate fecha);

    /**
     * Modelo de lectura: ya viene con el nombre, listo para mostrar.
     * Para agrupar por persona se usa empleadoId, nunca el nombre (puede haber homónimos).
     */
    record RegistroDelDia(Long marcacionId, Long empleadoId, String nombre, String iniciales,
                          TipoMarcacion tipo, Instant fechaHora) {
    }
}
