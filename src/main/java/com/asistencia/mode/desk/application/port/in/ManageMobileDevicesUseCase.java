package com.asistencia.mode.desk.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.time.Instant;
import java.util.List;

/** Panel: qué celulares están registrados y liberar el de un empleado que cambió de celular. */
public interface ManageMobileDevicesUseCase {

    List<RegisteredDevice> registrados(Long companyId);

    /**
     * Libera el celular del empleado y cierra su sesión del celular. Si no tenía, no pasa nada.
     *
     * @return true si tenía un celular registrado
     */
    boolean liberar(Long companyId, Long employeeId, Actor quien, String ip);

    record RegisteredDevice(Long employeeId, Instant registeredAt) {
    }
}
