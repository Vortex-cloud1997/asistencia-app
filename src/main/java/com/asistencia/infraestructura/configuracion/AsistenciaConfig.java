package com.asistencia.infraestructura.configuracion;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;
import java.util.Optional;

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

    /** Pasado este tiempo desde una ENTRADA, la siguiente marca es otra ENTRADA (se asume que olvidó la salida). */
    @WithDefault("16h")
    Duration duracionMaximaJornada();

    /** Una pausa más larga entre una SALIDA y la siguiente ENTRADA empieza otra jornada (la corta es el almuerzo). */
    @WithDefault("4h")
    Duration pausaMaximaJornada();

    /** Cada cuánto el celular pide un QR nuevo. Debe ser menor que la vigencia del token. */
    @WithDefault("8s")
    Duration renovacionQr();

    @WithDefault("5s")
    Duration renovacionFueraDeRed();

    Sesion sesion();

    Operator operator();

    interface Operator {

        /** SHA-256 (hex) de la llave del operador. Sin configurar, /api/operator queda cerrado. */
        Optional<String> keyHash();
    }

    Pwa pwa();

    interface Pwa {

        /** false = procedimiento correctivo: sw.js se desinstala solo en los teléfonos y borra su caché. */
        @WithDefault("true")
        boolean serviceWorker();
    }

    Login login();

    interface Login {

        /** Intentos fallidos permitidos por empresa + código dentro de la ventana. */
        @WithDefault("5")
        int maxFallosCuenta();

        /** Intentos fallidos permitidos por IP dentro de la ventana. */
        @WithDefault("20")
        int maxFallosIp();

        @WithDefault("15m")
        Duration ventana();
    }

    interface Sesion {

        /** La sesión vence tras este tiempo sin actividad válida (15 días). */
        @WithDefault("360h")
        Duration inactividad();

        /** La actividad se registra en la base como mucho una vez por este periodo. */
        @WithDefault("1h")
        Duration renovarCada();

        /** true = la cookie solo viaja por HTTPS. En desarrollo (http://localhost) va en false. */
        @WithDefault("true")
        boolean cookieSegura();
    }
}
