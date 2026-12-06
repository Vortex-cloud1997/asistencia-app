package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import com.asistencia.dominio.modelo.Marcacion;
import com.asistencia.dominio.modelo.UltimaMarcacion;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MarcacionRepositorio {

    Marcacion guardar(Marcacion marcacion);

    /**
     * La marcación más reciente del empleado, de cualquier día (solo tipo y hora).
     * Sin límite de día para que el intervalo mínimo también funcione alrededor de medianoche.
     */
    Optional<UltimaMarcacion> ultimaDe(Long empleadoId);

    List<RegistroDelDia> registrosEntre(Instant desde, Instant hasta);
}
