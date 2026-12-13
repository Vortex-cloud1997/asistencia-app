package com.asistencia.mode.desk.application.port.out;

import com.asistencia.mode.desk.domain.model.MobileDevice;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MobileDeviceRepository {

    /** El celular registrado (sin liberar) del empleado. */
    Optional<MobileDevice> activeFor(Long employeeId);

    /** Los celulares registrados de la empresa. */
    List<MobileDevice> activeOfCompany(Long companyId);

    void save(MobileDevice device);

    /** Libera el celular registrado del empleado, si tiene. @return true si había uno */
    boolean revokeActive(Long employeeId, Instant now);
}
