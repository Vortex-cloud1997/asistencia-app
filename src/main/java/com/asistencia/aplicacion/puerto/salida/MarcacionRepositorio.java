package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import com.asistencia.dominio.modelo.Marcacion;
import com.asistencia.dominio.modelo.TipoMarcacion;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MarcacionRepositorio {

    Marcacion guardar(Marcacion marcacion);

    /** Tipo de la última marcación del empleado entre dos instantes (el día, en la zona de la empresa). */
    Optional<TipoMarcacion> ultimoTipoEntre(Long empleadoId, Instant desde, Instant hasta);

    List<RegistroDelDia> registrosEntre(Instant desde, Instant hasta);
}
