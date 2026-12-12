package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.util.regex.Pattern;

/**
 * Empresa cliente. {@code code} es el código público del enlace (por ejemplo, ?empresa=vm).
 *
 * @param punchMode cómo marcan sus empleados
 * @param oficina   ubicación de la oficina; obligatoria en el modo escritorio, null en el modo tablet
 */
public record Company(Long id, String code, String name, String logoPath, String primaryColor, boolean active,
                      PunchMode punchMode, OfficeLocation oficina) {

    public Company {
        if (punchMode == PunchMode.DESK && oficina == null) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
    }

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
        return new Company(null, code, name.strip(), null, primaryColor, true, PunchMode.TABLET, null);
    }

    /** Pasa al modo escritorio con la ubicación de su oficina (o la cambia si ya lo estaba). */
    public Company enModoEscritorio(OfficeLocation ubicacion) {
        return new Company(id, code, name, logoPath, primaryColor, active, PunchMode.DESK, ubicacion);
    }

    /** Vuelve al modo tablet. La ubicación se descarta: no tiene uso fuera del modo escritorio. */
    public Company enModoTablet() {
        return new Company(id, code, name, logoPath, primaryColor, active, PunchMode.TABLET, null);
    }
}
