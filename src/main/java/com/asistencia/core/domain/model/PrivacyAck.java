package com.asistencia.core.domain.model;

import java.time.Instant;

/**
 * El «Entendido» de un empleado: qué versión del aviso leyó y cuándo. Se agrega, nunca se cambia.
 *
 * @param noticeId    la versión publicada por la empresa, o null si leyó la plantilla base
 * @param versionBase la versión de la plantilla base, o null si leyó la de la empresa
 */
public record PrivacyAck(Long id, Long companyId, Long employeeId, Long noticeId, Integer versionBase,
                         Instant aceptadoEn) {

    public PrivacyAck {
        if (companyId == null || employeeId == null || aceptadoEn == null
                || (noticeId == null) == (versionBase == null)) {
            throw new IllegalArgumentException("Un acuse apunta a un aviso de la empresa o a la plantilla base");
        }
    }

    public static PrivacyAck de(Long companyId, Long employeeId, ActivePrivacyNotice leido, Instant ahora) {
        return new PrivacyAck(null, companyId, employeeId, leido.noticeId(),
                leido.esBase() ? leido.version() : null, ahora);
    }
}
