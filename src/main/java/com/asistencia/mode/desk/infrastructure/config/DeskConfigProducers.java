package com.asistencia.mode.desk.infrastructure.config;

import com.asistencia.mode.desk.application.DeskRules;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/** {@code @Singleton} y no {@code @ApplicationScoped}: un record es final y no admite proxy. */
public class DeskConfigProducers {

    @Produces
    @Singleton
    DeskRules reglasEscritorio(DeskConfig config) {
        return new DeskRules(config.fueraDeZona());
    }
}
