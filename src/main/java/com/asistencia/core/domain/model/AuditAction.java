package com.asistencia.core.domain.model;

/**
 * Una acción que queda en la bitácora. Cada zona (núcleo, tablet, escritorio) declara las suyas en su propio
 * {@code enum}, así un modo se puede quitar sin tocar el núcleo. En la base se guarda {@link #name()}.
 */
public interface AuditAction {

    /** El código que se guarda, en mayúsculas (por ejemplo {@code EMPLOYEE_CREATED}). */
    String name();

    /** Sobre qué tipo de cosa actúa (por ejemplo {@code EMPLOYEE}). */
    String entidad();
}
