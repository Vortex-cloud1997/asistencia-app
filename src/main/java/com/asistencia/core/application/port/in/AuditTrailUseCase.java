package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.ActorType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** El historial de cambios de la empresa, para todos los roles del panel. */
public interface AuditTrailUseCase {

    int TAMANO_PAGINA = 50;

    /** Un rango de fechas abarca como mucho esto (protege al servidor). */
    int MESES_MAXIMOS = 3;

    /** Lo más reciente primero, de a {@link #TAMANO_PAGINA}. */
    List<AuditView> listar(Long companyId, AuditQuery consulta, int pagina);

    /**
     * Todos los filtros son opcionales.
     *
     * @param action     el código de la acción (por ejemplo {@code EMPLOYEE_PIN_RESET})
     * @param employeeId el empleado afectado
     * @param from       primer día, incluido (en la zona horaria de la empresa)
     * @param to         último día, incluido; con las dos fechas, el rango es de hasta {@link #MESES_MAXIMOS} meses
     */
    record AuditQuery(String action, Long employeeId, LocalDate from, LocalDate to) {

        public static final AuditQuery TODO = new AuditQuery(null, null, null, null);
    }

    record AuditView(Long id, Instant at, ActorType actorType, String actorName, String action, String entity,
                     Long entityId, Long employeeId, Map<String, ChangeView> changes) {
    }

    record ChangeView(Object before, Object after) {
    }
}
