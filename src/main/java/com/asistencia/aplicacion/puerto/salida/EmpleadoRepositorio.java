package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.Empleado;

import java.util.Optional;

public interface EmpleadoRepositorio {

    Optional<Empleado> porCodigo(Long companyId, String codigo);

    /** Sin bloqueo. Para registrar marcaciones usar {@link #porIdParaMarcar}. */
    Optional<Empleado> porId(Long id);

    /**
     * Bloquea la fila del empleado hasta el fin de la transacción para procesar sus
     * marcaciones en orden. Toda ruta que registre marcaciones debe usarlo.
     */
    Optional<Empleado> porIdParaMarcar(Long id);
}
