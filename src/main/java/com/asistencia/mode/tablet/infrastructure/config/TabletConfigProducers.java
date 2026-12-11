package com.asistencia.mode.tablet.infrastructure.config;

import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.mode.tablet.application.TabletRules;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/** {@code @Singleton} y no {@code @ApplicationScoped}: un record es final y no admite proxy. */
public class TabletConfigProducers {

    @Produces
    @Singleton
    TabletRules reglasTablet(AttendanceConfig config) {
        return new TabletRules(config.validarRed(), config.ventanaLatido(), config.renovacionFueraDeRed());
    }
}
