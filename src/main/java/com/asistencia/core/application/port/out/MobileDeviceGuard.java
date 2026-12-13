package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.Employee;

import java.time.Instant;
import java.util.Optional;

/**
 * Punto de extensión del ingreso desde el celular: un modo de marcación puede exigir que el empleado use
 * siempre el mismo celular. El núcleo trae una implementación que no exige nada; el modo escritorio pone la suya.
 * Así el núcleo no conoce los modos (lo verifica ArchitectureTest).
 */
public interface MobileDeviceGuard {

    /**
     * Se llama con el código y el PIN ya validados y la fila del empleado bloqueada, antes de abrir la sesión.
     *
     * @param secretoDelCelular el que trae el celular en su cookie (null si no trae)
     * @return el secreto nuevo que el celular debe guardar, o vacío si no hay nada que guardar
     * @throws com.asistencia.shared.domain.error.DomainException si este celular no puede ingresar
     */
    Optional<String> alIngresar(Company empresa, Employee empleado, String secretoDelCelular, Instant ahora);
}
