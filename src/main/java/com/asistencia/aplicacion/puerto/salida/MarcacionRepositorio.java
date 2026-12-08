package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import com.asistencia.dominio.modelo.Marcacion;
import com.asistencia.dominio.modelo.UltimaMarcacion;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MarcacionRepositorio {

    Marcacion guardar(Marcacion marcacion);

    /** Última marcación del empleado, de cualquier día. */
    Optional<UltimaMarcacion> ultimaDe(Long empleadoId);

    List<RegistroDelDia> registrosEntre(Long companyId, Instant desde, Instant hasta);
}
