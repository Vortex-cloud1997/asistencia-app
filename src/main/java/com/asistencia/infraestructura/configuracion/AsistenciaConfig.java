package com.asistencia.infraestructura.configuracion;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;

@ConfigMapping(prefix = "asistencia")
public interface AsistenciaConfig {

    @WithDefault("15s")
    Duration vigenciaToken();

    @WithDefault("3m")
    Duration ventanaLatido();

    @WithDefault("America/Guayaquil")
    String zonaHoraria();

    /** false = modo demo */
    @WithDefault("true")
    boolean validarRed();

    /** Tiempo mínimo entre dos marcaciones del mismo empleado. */
    @WithDefault("60s")
    Duration intervaloMinimoMarcacion();

    Sesion sesion();

    interface Sesion {

        /** Duración de la sesión en el celular. */
        @WithDefault("720h")
        Duration duracion();

        /** Sin valor por defecto: si falta, la aplicación no arranca. */
        String secreto();

        /** true = la cookie solo viaja por HTTPS. En desarrollo (http://localhost) va en false. */
        @WithDefault("true")
        boolean cookieSegura();
    }
}
