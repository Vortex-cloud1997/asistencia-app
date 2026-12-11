package com.asistencia.mode.tablet.application.port.out;

import com.asistencia.mode.tablet.domain.model.Device;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DeviceRepository {

    Optional<Device> porHuellaLlave(String huellaLlave);

    Optional<Device> porId(Long id);

    /** Todos los equipos de la empresa, activos o no, en orden de registro. */
    List<Device> deEmpresa(Long companyId);

    /** Equipos ACTIVOS de la empresa cuyo último latido llegó después de "desde". */
    List<Device> conLatidoDesde(Long companyId, Instant desde);

    /** Inserta si no tiene id; si lo tiene, actualiza latido y estado. Devuelve el equipo con su id. */
    Device guardar(Device equipo);
}
