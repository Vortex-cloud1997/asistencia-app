package com.asistencia.core.domain.model;

/**
 * El aviso que rige hoy en una empresa: la última versión que publicó o, si nunca publicó, la plantilla base.
 *
 * @param noticeId         la versión publicada, o null si rige la base
 * @param version          número de la versión publicada, o de la plantilla base
 * @param texto            con marcadores, sin rellenar
 * @param contacto         null = «Recursos Humanos de {empresa}»
 * @param diasConservacion días que se guardan fotos y coordenadas
 */
public record ActivePrivacyNotice(Long noticeId, int version, String texto, String contacto, int diasConservacion) {

    private static final String PREFIJO_BASE = "base-";
    private static final String PREFIJO_EMPRESA = "empresa-";

    public static ActivePrivacyNotice de(PrivacyNotice publicado) {
        return new ActivePrivacyNotice(publicado.id(), publicado.version(), publicado.texto(), publicado.contacto(),
                publicado.diasConservacion());
    }

    public static ActivePrivacyNotice base(int diasPorDefecto) {
        return new ActivePrivacyNotice(null, PrivacyNoticeTemplate.VERSION, PrivacyNoticeTemplate.TEXTO, null,
                diasPorDefecto);
    }

    /** Cómo se nombra una versión de la plantilla base, también una anterior que aceptó alguien. */
    public static String claveDeBase(int version) {
        return PREFIJO_BASE + version;
    }

    public boolean esBase() {
        return noticeId == null;
    }

    /**
     * Cómo se identifica la versión ante el empleado ("base-1", "empresa-3"): la app la devuelve al tocar
     * «Entendido» y, si ya no es la vigente, se le muestra la nueva.
     */
    public String clave() {
        return esBase() ? claveDeBase(version) : PREFIJO_EMPRESA + version;
    }

    public String contactoPara(String nombreEmpresa) {
        return contacto != null ? contacto : "Recursos Humanos de " + nombreEmpresa;
    }

    /** El texto que lee el empleado. Se muestra como texto plano, nunca como HTML. */
    public String rellenar(String nombreEmpresa) {
        return texto.replace("{empresa}", nombreEmpresa)
                .replace("{contacto}", contactoPara(nombreEmpresa))
                .replace("{dias}", String.valueOf(diasConservacion));
    }

    /** ¿Este «Entendido» corresponde a la versión vigente? */
    public boolean cubiertoPor(PrivacyAck acuse) {
        if (acuse == null) {
            return false;
        }
        return esBase()
                ? acuse.noticeId() == null && acuse.versionBase() != null && acuse.versionBase() == version
                : noticeId.equals(acuse.noticeId());
    }
}
