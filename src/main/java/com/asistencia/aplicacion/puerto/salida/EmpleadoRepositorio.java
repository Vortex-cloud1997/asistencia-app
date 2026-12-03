package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.Empleado;

import java.util.Optional;

/** Puerto de salida: dónde viven los empleados. Hoy PostgreSQL; mañana podría ser otra cosa. */
public interface EmpleadoRepositorio {

    Optional<Empleado> porCodigo(String codigo);

    Optional<Empleado> porId(Long id);
}
