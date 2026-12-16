package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.OutOfZonePolicy;

/** Las reglas de marcación de la empresa. Solo la ADMIN las cambia y cada cambio queda en la bitácora. */
public interface CompanyRulesUseCase {

    RulesView actuales(Long companyId);

    /** Sin cambios no se guarda ni se audita nada. */
    RulesView cambiar(Long companyId, ChangeRules cambio, Actor quien, String ip);

    /** @param version la que vio la administradora; si ya cambió, 409 */
    record ChangeRules(Integer minIntervalSeconds, Integer maxWorkdayHours, OutOfZonePolicy outOfZone,
                       Boolean validateNetwork, Integer version) {
    }

    /** @param byDefault true mientras la empresa use las reglas del despliegue (nunca las guardó) */
    record RulesView(long minIntervalSeconds, long maxWorkdayHours, OutOfZonePolicy outOfZone,
                     boolean validateNetwork, int version, boolean byDefault) {
    }
}
