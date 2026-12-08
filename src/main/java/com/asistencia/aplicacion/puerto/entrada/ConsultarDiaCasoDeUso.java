package com.asistencia.aplicacion.puerto.entrada;

import com.asistencia.dominio.modelo.TipoMarcacion;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface ConsultarDiaCasoDeUso {

    List<RegistroDelDia> consultar(String empresa, LocalDate fecha);

    /** Para agrupar por persona usar {@code empleadoId}: el nombre puede repetirse. */
    record RegistroDelDia(Long marcacionId, Long empleadoId, String nombre, String iniciales,
                          TipoMarcacion tipo, Instant fechaHora) {
    }
}
