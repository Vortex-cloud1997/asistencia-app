package com.asistencia.mode.desk.domain.model;

import com.asistencia.core.domain.model.AuditAction;
import com.asistencia.core.domain.model.CoreAuditAction.Entidad;

/** Las acciones del modo escritorio que quedan en la bitácora. */
public enum DeskAuditAction implements AuditAction {

    /** Activó el modo escritorio o cambió la ubicación de la oficina principal. */
    DESK_MODE_CONFIGURED(Entidad.COMPANY),
    /** Volvió al modo tablet. */
    DESK_MODE_DISABLED(Entidad.COMPANY),
    /** Liberó el celular registrado de un empleado. */
    MOBILE_DEVICE_RELEASED(Entidad.EMPLOYEE);

    private final String entidad;

    DeskAuditAction(String entidad) {
        this.entidad = entidad;
    }

    @Override
    public String entidad() {
        return entidad;
    }
}
