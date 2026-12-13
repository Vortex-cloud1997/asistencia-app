package com.asistencia.mode.desk.infrastructure.config;

import com.asistencia.mode.desk.application.DeskRules.OutOfZonePolicy;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/** Propiedades del modo escritorio. */
@ConfigMapping(prefix = "asistencia.ubicacion")
public interface DeskConfig {

    /** {@code REGISTRAR} (por defecto) o {@code RECHAZAR}. */
    @WithDefault("REGISTRAR")
    OutOfZonePolicy fueraDeZona();
}
