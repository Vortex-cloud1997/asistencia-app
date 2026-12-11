package com.asistencia.core.infrastructure.config;

import com.asistencia.core.application.AdminRules;
import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.SessionRules;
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

    @Produces
    @Singleton
    AdminRules reglasAdmin(AttendanceConfig config) {
        return new AdminRules(config.admin().inactivity(), config.admin().renewEvery(), config.admin().linkValidity(),
                config.publicUrl().map(String::strip).filter(u -> !u.isEmpty()));
    }

    /** Inyectable para fijar el tiempo en las pruebas. */
    @Produces
    @Singleton
    Clock reloj() {
        return Clock.systemUTC();
    }
}
