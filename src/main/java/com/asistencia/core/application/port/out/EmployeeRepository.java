package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.Employee;

import java.util.List;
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

    /** Todos los empleados de la empresa, activos o no, ordenados por código. */
    List<Employee> deEmpresa(Long companyId);

    /** Cuántos empleados activos tiene la sede. */
    long activosEnSede(Long siteId);

    /** Inserta si no tiene id; si lo tiene, actualiza sede, PIN y estado (código, nombre y cargo no cambian aquí). */
    Employee guardar(Employee employee);
}
