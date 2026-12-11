package com.asistencia.core.application.port.in;

/** Identidad pública de una empresa activa, para presentar el ingreso. No concede acceso. */
public interface CompanyBrandingUseCase {

    CompanyBranding branding(String code);

    record CompanyBranding(String code, String name, String logoPath, String primaryColor) {
    }
}
