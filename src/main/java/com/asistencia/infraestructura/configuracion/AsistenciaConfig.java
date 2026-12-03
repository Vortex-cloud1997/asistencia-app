package com.asistencia.infraestructura.configuracion;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

/** Lee las propiedades asistencia.* de application.properties (o de variables de entorno). */
@ConfigMapping(prefix = "asistencia")
public interface AsistenciaConfig {

    /** asistencia.vigencia-token / ASISTENCIA_VIGENCIA_TOKEN */
    @WithDefault("10s")
    Duration vigenciaToken();

    @WithDefault("3m")
    Duration ventanaLatido();

    @WithDefault("America/Guayaquil")
    String zonaHoraria();

    /** false = modo demo */
    @WithDefault("true")
    boolean validarRed();
}
