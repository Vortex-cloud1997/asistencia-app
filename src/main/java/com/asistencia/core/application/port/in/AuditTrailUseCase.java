package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.ActorType;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** El historial de cambios de la empresa, para todos los roles del panel. */
public interface AuditTrailUseCase {

    int TAMANO_PAGINA = 50;

    /** Lo más reciente primero, de a {@link #TAMANO_PAGINA}. */
    List<AuditView> listar(Long companyId, int pagina);

    record AuditView(Long id, Instant at, ActorType actorType, String actorName, String action, String entity,
                     Long entityId, Map<String, ChangeView> changes) {
    }

    record ChangeView(Object before, Object after) {
    }
}
