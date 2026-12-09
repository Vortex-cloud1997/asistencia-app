package com.asistencia.infraestructura.configuracion;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.ReglasSesion;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import java.time.Clock;
import java.time.ZoneId;

/** {@code @Singleton} y no {@code @ApplicationScoped}: un record es final y no admite proxy. */
public class ConfiguracionAplicacion {

    @Produces
    @Singleton
    ReglasAsistencia reglas(AsistenciaConfig config) {
        return new ReglasAsistencia(config.vigenciaToken(), config.ventanaLatido(),
                ZoneId.of(config.zonaHoraria()), config.validarRed(),
                config.intervaloMinimoMarcacion(), config.duracionMaximaJornada(), config.pausaMaximaJornada(),
                config.renovacionQr(), config.renovacionFueraDeRed());
    }

    @Produces
    @Singleton
    ReglasSesion reglasSesion(AsistenciaConfig config) {
        return new ReglasSesion(config.sesion().inactividad(), config.sesion().renovarCada(),
                config.login().maxFallosCuenta(), config.login().maxFallosIp(), config.login().ventana());
    }

    /** Inyectable para fijar el tiempo en las pruebas. */
    @Produces
    @Singleton
    Clock reloj() {
        return Clock.systemUTC();
    }
}
