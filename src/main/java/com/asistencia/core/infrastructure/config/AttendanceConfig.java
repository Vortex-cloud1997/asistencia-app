package com.asistencia.core.infrastructure.config;

import com.asistencia.core.domain.model.OutOfZonePolicy;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.time.Duration;
import java.util.Optional;

@ConfigMapping(prefix = "asistencia")
public interface AttendanceConfig {

    @WithDefault("15s")
    Duration vigenciaToken();

    @WithDefault("3m")
    Duration ventanaLatido();

    @WithDefault("America/Guayaquil")
    String zonaHoraria();

    /**
     * Valor por defecto de cada empresa (lo cambia su ADMIN en el panel). false = modo demo: la tablet no compara
     * la red del celular con la suya.
     */
    @WithDefault("true")
    boolean validarRed();

    /** Valor por defecto de cada empresa: tiempo mínimo entre dos marcaciones del mismo empleado. */
    @WithDefault("60s")
    Duration intervaloMinimoMarcacion();

    /**
     * Valor por defecto de cada empresa, en horas enteras: pasado este tiempo desde una ENTRADA, la siguiente marca
     * es otra ENTRADA (se asume que olvidó la salida).
     */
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

    Session sesion();

    Ubicacion ubicacion();

    Privacidad privacidad();

    interface Privacidad {

        /** Días que se guardan fotos y coordenadas si la empresa no publicó su aviso (asistencia.privacidad.dias-fotos). */
        @WithDefault("90")
        int diasFotos();

        /**
         * Cuándo corre el borrado diario de fotos y ubicaciones vencidas, en la zona de asistencia.zona-horaria
         * (asistencia.privacidad.borrado-cron; formato de Quartz: segundo minuto hora día mes día-de-semana).
         */
        @WithDefault("0 0 2 * * ?")
        String borradoCron();
    }

    interface Ubicacion {

        /** Valor por defecto de cada empresa: {@code REGISTRAR} o {@code RECHAZAR} (asistencia.ubicacion.fuera-de-zona). */
        @WithDefault("REGISTRAR")
        OutOfZonePolicy fueraDeZona();
    }

    Operator operator();

    /** Base pública para armar enlaces de acceso, p. ej. https://dominio/asistencia (asistencia.public-url). */
    Optional<String> publicUrl();

    Admin admin();

    interface Admin {

        /** Sin uso durante este tiempo, la sesión del panel vence. */
        @WithDefault("8h")
        Duration inactivity();

        /** La actividad se registra en la base como mucho con esta frecuencia. */
        @WithDefault("5m")
        Duration renewEvery();

        /** Vigencia de un enlace de activación o restablecimiento. */
        @WithDefault("48h")
        Duration linkValidity();
    }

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

    interface Session {

        /** La sesión del celular vence tras este tiempo sin actividad válida (15 días). */
        @WithDefault("360h")
        Duration inactividad();

        /** La sesión de la PC (modo escritorio) vence antes: la pantalla puede quedar a la vista de otros. */
        @WithDefault("8h")
        Duration inactividadEscritorio();

        /** La actividad se registra en la base como mucho una vez por este periodo. */
        @WithDefault("1h")
        Duration renovarCada();

        /** true = la cookie solo viaja por HTTPS. En desarrollo (http://localhost) va en false. */
        @WithDefault("true")
        boolean cookieSegura();
    }
}
