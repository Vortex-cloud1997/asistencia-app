package com.asistencia.core.application;

import com.asistencia.core.domain.model.PrivacyNotice;

/**
 * Los días que se guardan las fotos y las coordenadas de cada marca mientras la empresa no publique su propio aviso
 * ({@code asistencia.privacidad.dias-fotos}, 90 por defecto). Fuera de 30–365 la app no arranca.
 */
public record PrivacyRules(int diasPorDefecto) {

    public PrivacyRules {
        if (!PrivacyNotice.diasValidos(diasPorDefecto)) {
            throw new IllegalArgumentException("asistencia.privacidad.dias-fotos debe estar entre "
                    + PrivacyNotice.DIAS_MINIMOS + " y " + PrivacyNotice.DIAS_MAXIMOS + " (vino " + diasPorDefecto + ")");
        }
    }
}
