package com.asistencia.infrastructure.config;

import com.asistencia.application.AttendanceRules;
import com.asistencia.application.SessionRules;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import java.time.Clock;
import java.time.ZoneId;

/** {@code @Singleton} y no {@code @ApplicationScoped}: un record es final y no admite proxy. */
public class AppConfigProducers {

    @Produces
    @Singleton
    AttendanceRules reglas(AttendanceConfig config) {
        return new AttendanceRules(config.vigenciaToken(), config.ventanaLatido(),
                ZoneId.of(config.zonaHoraria()), config.validarRed(),
                config.intervaloMinimoMarcacion(), config.duracionMaximaJornada(), config.pausaMaximaJornada(),
                config.renovacionQr(), config.renovacionFueraDeRed());
    }

    @Produces
    @Singleton
    SessionRules reglasSesion(AttendanceConfig config) {
        return new SessionRules(config.sesion().inactividad(), config.sesion().renovarCada(),
                config.login().maxFallosCuenta(), config.login().maxFallosIp(), config.login().ventana());
    }

    /** Inyectable para fijar el tiempo en las pruebas. */
    @Produces
    @Singleton
    Clock reloj() {
        return Clock.systemUTC();
    }
}
