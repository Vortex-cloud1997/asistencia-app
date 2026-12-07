package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.Empleado;

import java.util.Optional;

/** Puerto de salida: dónde viven los empleados. Hoy PostgreSQL; mañana podría ser otra cosa. */
public interface EmpleadoRepositorio {

    Optional<Empleado> porCodigo(String codigo);

    /** Lectura simple, SIN bloqueo. No usar para registrar marcaciones: para eso, {@link #porIdParaMarcar}. */
    Optional<Empleado> porId(Long id);

    /**
     * Obtiene al empleado para registrarle una marcación. Bloquea su fila hasta que
     * termine la transacción actual, para que sus marcaciones se procesen una por una.
     * Toda ruta que registre marcaciones debe pasar por aquí, dentro de una transacción.
     */
    Optional<Empleado> porIdParaMarcar(Long id);
}
