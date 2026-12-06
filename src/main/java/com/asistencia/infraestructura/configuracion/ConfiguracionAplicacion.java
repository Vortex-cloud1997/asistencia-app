package com.asistencia.infraestructura.configuracion;

import com.asistencia.aplicacion.ReglasAsistencia;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Aquí la infraestructura "enchufa" lo que la aplicación necesita y no puede crear sola.
 * @Singleton (no @ApplicationScoped) porque un record es final y no admite proxy.
 */
public class ConfiguracionAplicacion {

    @Produces
    @Singleton
    ReglasAsistencia reglas(AsistenciaConfig config) {
        return new ReglasAsistencia(config.vigenciaToken(), config.ventanaLatido(),
                ZoneId.of(config.zonaHoraria()), config.validarRed(),
                config.intervaloMinimoMarcacion());
    }

    /** Un reloj inyectable: en las pruebas se reemplaza por uno fijo y el tiempo deja de ser un problema. */
    @Produces
    @Singleton
    Clock reloj() {
        return Clock.systemUTC();
    }
}
