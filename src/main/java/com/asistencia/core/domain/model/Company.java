package com.asistencia.core.domain.model;

import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;

import java.util.regex.Pattern;

/** Empresa cliente. {@code code} es el código público del enlace (por ejemplo, ?empresa=vm). */
public record Company(Long id, String code, String name, String logoPath, String primaryColor, boolean active) {

    private static final Pattern CODIGO = Pattern.compile("[a-z0-9-]{1,30}");
    private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");

    /** Empresa nueva y activa. Las mismas reglas que la tabla, para fallar con un mensaje claro. */
    public static Company create(String code, String name, String primaryColor) {
        boolean valida = code != null && CODIGO.matcher(code).matches()
                && name != null && !name.isBlank() && name.length() <= 120
                && (primaryColor == null || COLOR.matcher(primaryColor).matches());
        if (!valida) {
            throw new AttendanceException(Reason.DATOS_NO_VALIDOS);
        }
        return new Company(null, code, name.strip(), null, primaryColor, true);
    }
}
