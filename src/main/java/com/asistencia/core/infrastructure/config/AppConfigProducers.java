package com.asistencia.core.infrastructure.config;

import com.asistencia.core.application.AdminRules;
import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.CompanyRulesDefaults;
import com.asistencia.core.application.PrivacyRules;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.domain.model.CompanyRules;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import java.time.Clock;
import java.time.ZoneId;

/** {@code @Singleton} y no {@code @ApplicationScoped}: un record es final y no admite proxy. */
public class AppConfigProducers {

    @Produces
    @Singleton
    AttendanceRules reglas(AttendanceConfig config) {
        return new AttendanceRules(config.vigenciaToken(), ZoneId.of(config.zonaHoraria()),
                config.pausaMaximaJornada(), config.renovacionQr());
    }

    /** Si las propiedades están fuera de rango, la app no arranca (REGLAS_NO_VALIDAS). */
    @Produces
    @Singleton
    CompanyRulesDefaults reglasPorDefecto(AttendanceConfig config) {
        return new CompanyRulesDefaults(new CompanyRules(config.intervaloMinimoMarcacion(),
                config.duracionMaximaJornada(), config.ubicacion().fueraDeZona(), config.validarRed(), 0));
    }

    @Produces
    @Singleton
    SessionRules reglasSesion(AttendanceConfig config) {
        return new SessionRules(config.sesion().inactividad(), config.sesion().inactividadEscritorio(),
                config.sesion().renovarCada(),
                config.login().maxFallosCuenta(), config.login().maxFallosIp(), config.login().ventana());
    }

    @Produces
    @Singleton
    AdminRules reglasAdmin(AttendanceConfig config) {
        return new AdminRules(config.admin().inactivity(), config.admin().renewEvery(), config.admin().linkValidity(),
                config.publicUrl().map(String::strip).filter(u -> !u.isEmpty()));
    }

    /** Si los días están fuera de 30–365, la app no arranca. */
    @Produces
    @Singleton
    PrivacyRules reglasPrivacidad(AttendanceConfig config) {
        return new PrivacyRules(config.privacidad().diasFotos());
    }

    /** Inyectable para fijar el tiempo en las pruebas. */
    @Produces
    @Singleton
    Clock reloj() {
        return Clock.systemUTC();
    }
}
