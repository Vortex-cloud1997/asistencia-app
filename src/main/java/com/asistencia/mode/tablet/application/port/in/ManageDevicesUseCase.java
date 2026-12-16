package com.asistencia.mode.tablet.application.port.in;

import java.time.Instant;
import java.util.List;

/** Operador: registra, lista y desactiva las tablets (dispositivos) de una empresa. */
public interface ManageDevicesUseCase {

    /** La llave solo viaja en esta respuesta; en la base queda su huella. */
    /** @param siteId la sede donde queda la tablet; null = la principal */
    RegisteredDevice register(String companyCode, String name, Long siteId);

    List<DeviceSummary> list(String companyCode);

    void deactivate(Long deviceId);

    record RegisteredDevice(Long id, String name, String key) {
    }

    record DeviceSummary(Long id, String name, boolean active, Instant lastHeartbeat, Long siteId) {
    }
}
