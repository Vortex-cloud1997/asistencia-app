package com.asistencia.mode.desk.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

/** Operador: pasa una empresa al modo escritorio con la ubicación de su oficina, o la devuelve al modo tablet. */
public interface ConfigureDeskModeUseCase {

    /** Activa el modo escritorio o, si ya lo estaba, cambia la ubicación. Todos los datos son obligatorios. */
    DeskSettings activar(String codigoEmpresa, Double latitud, Double longitud, Integer radioMetros, Actor quien,
                         String ip);

    /** Ubicación configurada; falla si la empresa no está en el modo escritorio. */
    DeskSettings consultar(String codigoEmpresa);

    /** Vuelve al modo tablet. */
    void desactivar(String codigoEmpresa, Actor quien, String ip);

    /** Modo actual y, si es escritorio, la ubicación. Para el panel, que muestra los dos estados. */
    PunchSettings ajustes(String codigoEmpresa);

    record DeskSettings(String code, double latitude, double longitude, int radiusM) {
    }

    /** latitude, longitude y radiusM son null en el modo tablet. */
    record PunchSettings(String punchMode, Double latitude, Double longitude, Integer radiusM) {
    }
}
