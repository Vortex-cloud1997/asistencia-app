package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.Instant;

/**
 * Una versión del aviso de privacidad que publicó una empresa. Nunca se cambia: para corregir algo se publica la
 * versión siguiente, y así la empresa puede mostrar qué texto exacto leyó cada empleado.
 *
 * <p>El texto puede llevar los marcadores {@code {empresa}}, {@code {contacto}} y {@code {dias}}; se rellenan al
 * mostrarlo (ver {@link ActivePrivacyNotice}).
 *
 * @param version          1, 2, 3… dentro de la empresa
 * @param contacto         a quién escribir para ejercer los derechos; vacío = «Recursos Humanos de la empresa»
 * @param diasConservacion días que se guardan las fotos y las coordenadas de cada marca antes de borrarlas
 * @param publicadoPor     la administradora que la publicó
 */
public record PrivacyNotice(Long id, Long companyId, int version, String texto, String contacto,
                            int diasConservacion, Long publicadoPor, Instant publicadoEn) {

    public static final int TEXTO_MAXIMO = 8000;
    public static final int CONTACTO_MAXIMO = 200;
    public static final int DIAS_MINIMOS = 30;
    public static final int DIAS_MAXIMOS = 365;

    public PrivacyNotice {
        texto = texto == null ? null : texto.strip();
        contacto = contacto == null || contacto.isBlank() ? null : contacto.strip();
        if (version < 1 || texto == null || texto.isEmpty() || texto.length() > TEXTO_MAXIMO
                || (contacto != null && contacto.length() > CONTACTO_MAXIMO) || !diasValidos(diasConservacion)
                || publicadoEn == null) {
            throw new DomainException(CoreError.AVISO_NO_VALIDO);
        }
    }

    /**
     * La versión que sigue a la vigente de la empresa.
     *
     * @param versionAnterior la última que publicó la empresa, o 0 si nunca publicó
     */
    public static PrivacyNotice publicar(Long companyId, int versionAnterior, String texto, String contacto,
                                         int diasConservacion, Long publicadoPor, Instant ahora) {
        return new PrivacyNotice(null, companyId, versionAnterior + 1, texto, contacto, diasConservacion,
                publicadoPor, ahora);
    }

    public static boolean diasValidos(int dias) {
        return dias >= DIAS_MINIMOS && dias <= DIAS_MAXIMOS;
    }
}
