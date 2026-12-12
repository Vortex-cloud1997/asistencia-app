package com.asistencia.core.application.port.in;

/** Identidad pública de una empresa activa, para presentar el ingreso. No concede acceso. */
public interface CompanyBrandingUseCase {

    CompanyBranding branding(String code);

    /** @param punchMode TABLET o DESK: el celular muestra su QR o el botón «Marcar». Nunca la ubicación de la oficina. */
    record CompanyBranding(String code, String name, String logoPath, String primaryColor, String punchMode) {
    }
}
