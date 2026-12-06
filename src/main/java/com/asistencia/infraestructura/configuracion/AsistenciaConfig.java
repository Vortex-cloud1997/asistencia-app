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

    /** Tiempo mínimo entre dos marcaciones del mismo empleado. ASISTENCIA_INTERVALO_MINIMO_MARCACION */
    @WithDefault("60s")
    Duration intervaloMinimoMarcacion();

    Sesion sesion();

    interface Sesion {

        /** Cuánto dura la sesión en el celular antes de pedir el PIN otra vez. */
        @WithDefault("720h")
        Duration duracion();

        /**
         * Secreto para firmar las cookies. SIN valor por defecto a propósito:
         * si falta en producción, la app no arranca (mejor que firmar con un secreto conocido).
         */
        String secreto();

        /** true = la cookie solo viaja por HTTPS. En desarrollo (http://localhost) va en false. */
        @WithDefault("true")
        boolean cookieSegura();
    }
}
