package com.asistencia.mode.tablet.domain.model;

import com.asistencia.core.domain.model.AuditAction;

/** Las acciones del modo tablet que quedan en la bitácora (las hace el operador). */
public enum TabletAuditAction implements AuditAction {

    TABLET_REGISTERED,
    TABLET_DEACTIVATED;

    @Override
    public String entidad() {
        return "TABLET";
    }
}
