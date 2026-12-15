package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.util.regex.Pattern;

/**
 * Empresa cliente. {@code code} es el código público del enlace (por ejemplo, ?empresa=vm).
 *
 * @param punchMode cómo marcan sus empleados. Las ubicaciones están en sus sedes ({@link OfficeSite})
 */
public record Company(Long id, String code, String name, String logoPath, String primaryColor, boolean active,
                      PunchMode punchMode) {

    private static final Pattern CODIGO = Pattern.compile("[a-z0-9-]{1,30}");
    private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");

    /** Empresa nueva y activa. Las mismas reglas que la tabla, para fallar con un mensaje claro. */
    public static Company create(String code, String name, String primaryColor) {
        boolean valida = code != null && CODIGO.matcher(code).matches()
                && name != null && !name.isBlank() && name.length() <= 120
                && (primaryColor == null || COLOR.matcher(primaryColor).matches());
        if (!valida) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        return new Company(null, code, name.strip(), null, primaryColor, true, PunchMode.TABLET);
    }

    /** Pasa al modo escritorio. La ubicación de la sede principal la exige quien lo activa. */
    public Company enModoEscritorio() {
        return new Company(id, code, name, logoPath, primaryColor, active, PunchMode.DESK);
    }

    /** Vuelve al modo tablet. Las sedes conservan su ubicación. */
    public Company enModoTablet() {
        return new Company(id, code, name, logoPath, primaryColor, active, PunchMode.TABLET);
    }
}
