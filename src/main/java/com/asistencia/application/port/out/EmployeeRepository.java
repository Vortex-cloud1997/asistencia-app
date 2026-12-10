package com.asistencia.application.port.out;

import com.asistencia.domain.model.Employee;

import java.util.Optional;

public interface EmployeeRepository {

    Optional<Employee> porCodigo(Long companyId, String codigo);

    /** Sin bloqueo. Para registrar marcaciones usar {@link #porIdParaMarcar}. */
    Optional<Employee> porId(Long id);

    /**
     * Bloquea la fila del empleado hasta el fin de la transacción para procesar sus
     * marcaciones en orden. Toda ruta que registre marcaciones debe usarlo.
     */
    Optional<Employee> porIdParaMarcar(Long id);
}
