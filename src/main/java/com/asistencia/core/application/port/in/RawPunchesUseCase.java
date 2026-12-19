package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.PunchCorrection.Reason;
import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Las marcaciones tal cual, una por fila, sin cuentas: para revisar un reclamo, calcular aparte (almuerzo, horas
 * extras) o pasarlas a otro sistema. Los resúmenes (por día y novedades de nómina) son otros casos de uso.
 */
public interface RawPunchesUseCase {

    /** Como mucho este número de días por consulta (unos 3 meses): protege al servidor. */
    int DIAS_MAXIMOS = 92;

    List<RawPunchView> entre(Long companyId, RawPunchQuery consulta);

    /**
     * @param employeeId      solo las de este empleado (null = todos)
     * @param siteId          solo las marcadas en esta sede (null = todas)
     * @param includeAnnulled también las anuladas (por defecto no: el panel no lo usa por ahora)
     */
    record RawPunchQuery(LocalDate from, LocalDate to, Long employeeId, Long siteId, boolean includeAnnulled) {
    }

    /**
     * Una marca. Sin coordenadas ni nota (privacidad): solo la sede y si estaba fuera de zona.
     *
     * @param site       sede donde se marcó (null en las de casa y las manuales)
     * @param outOfZone  solo en las del celular: lejos de la sede o sin ubicación
     * @param reason     motivo de la corrección que la creó (manual) o la anuló; null si no
     * @param dataPurged su foto y su ubicación se borraron por el plazo del aviso de privacidad
     */
    record RawPunchView(Long id, Long employeeId, String employeeCode, String employeeName, PunchType type,
                        Instant at, PunchOrigin origin, String site, boolean otherSite, boolean remoteWork,
                        boolean outOfZone, boolean withPhoto, boolean annulled, Reason reason,
                        boolean selfCorrection, boolean dataPurged) {
    }
}
