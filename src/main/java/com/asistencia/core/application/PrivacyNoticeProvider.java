package com.asistencia.core.application;

import com.asistencia.core.application.port.out.PrivacyNoticeRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.ActivePrivacyNotice;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * El aviso de privacidad que rige en cada empresa (el suyo o la plantilla base) y si un empleado ya lo aceptó. Lo
 * usan los servicios de marcar de cada modo: sin «Entendido» de la versión vigente, no se marca.
 */
@ApplicationScoped
public class PrivacyNoticeProvider {

    private final PrivacyNoticeRepository avisos;
    private final PrivacyRules reglas;

    public PrivacyNoticeProvider(PrivacyNoticeRepository avisos, PrivacyRules reglas) {
        this.avisos = avisos;
        this.reglas = reglas;
    }

    public ActivePrivacyNotice vigente(Long companyId) {
        return avisos.ultima(companyId).map(ActivePrivacyNotice::de)
                .orElseGet(() -> ActivePrivacyNotice.base(reglas.diasPorDefecto()));
    }

    public boolean aceptado(Long companyId, Long employeeId) {
        return vigente(companyId).cubiertoPor(avisos.ultimoAcuse(companyId, employeeId).orElse(null));
    }

    /** AVISO_PENDIENTE (403) si el empleado no aceptó la versión vigente. */
    public void exigirAceptado(Long companyId, Long employeeId) {
        if (!aceptado(companyId, employeeId)) {
            throw new DomainException(CoreError.AVISO_PENDIENTE);
        }
    }
}
