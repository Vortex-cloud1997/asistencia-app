package com.asistencia.core.domain.model;

import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;

import java.util.regex.Pattern;

/**
 * Empleado de una empresa. Inmutable: cada cambio devuelve una copia.
 *
 * @param pinTemporal true mientras el PIN sea el que generó el panel; debe cambiarlo antes de marcar
 */
public record Employee(Long id, Long companyId, String codigo, String nombre, String cargo, String pinHash,
                       boolean activo, boolean pinTemporal) {

    private static final Pattern CODIGO = Pattern.compile("[A-Za-z0-9-]{1,10}");
    private static final Pattern PIN = Pattern.compile("\\d{4}");

    /** Alta desde el panel: activo y con PIN temporal. Mismas reglas que la tabla, con un mensaje claro. */
    public static Employee nuevo(Long companyId, String codigo, String nombre, String cargo, String pinHash) {
        String codigoLimpio = codigo == null ? "" : codigo.strip();
        String cargoLimpio = cargo == null || cargo.isBlank() ? null : cargo.strip();
        boolean valido = CODIGO.matcher(codigoLimpio).matches()
                && nombre != null && !nombre.isBlank() && nombre.strip().length() <= 120
                && (cargoLimpio == null || cargoLimpio.length() <= 80);
        if (!valido) {
            throw new AttendanceException(Reason.DATOS_NO_VALIDOS);
        }
        return new Employee(null, companyId, codigoLimpio, nombre.strip(), cargoLimpio, pinHash, true, true);
    }

    /** 4 dígitos y nada obvio: todos iguales (0000) ni seguidos (1234, 4321). */
    public static void exigirPinValido(String pin) {
        if (pin == null || !PIN.matcher(pin).matches() || esObvio(pin)) {
            throw new AttendanceException(Reason.PIN_NO_VALIDO);
        }
    }

    public static boolean esObvio(String pin) {
        boolean iguales = true;
        boolean subiendo = true;
        boolean bajando = true;
        for (int i = 1; i < pin.length(); i++) {
            int diferencia = pin.charAt(i) - pin.charAt(i - 1);
            iguales &= diferencia == 0;
            subiendo &= diferencia == 1;
            bajando &= diferencia == -1;
        }
        return iguales || subiendo || bajando;
    }

    /** Una sesión válida no basta: el empleado debe seguir activo. */
    public void exigirActivo() {
        if (!activo) {
            throw new AttendanceException(Reason.EMPLEADO_INACTIVO);
        }
    }

    /** Con PIN temporal no hay QR: primero debe definir el suyo. */
    public void exigirPinDefinitivo() {
        if (pinTemporal) {
            throw new AttendanceException(Reason.PIN_TEMPORAL);
        }
    }

    public Employee conPinTemporal(String hash) {
        return new Employee(id, companyId, codigo, nombre, cargo, hash, activo, true);
    }

    public Employee conPinDefinitivo(String hash) {
        return new Employee(id, companyId, codigo, nombre, cargo, hash, activo, false);
    }

    public Employee desactivado() {
        return new Employee(id, companyId, codigo, nombre, cargo, pinHash, false, pinTemporal);
    }

    public Employee reactivado() {
        return new Employee(id, companyId, codigo, nombre, cargo, pinHash, true, pinTemporal);
    }

    /** "María Fernanda López" → "MF". */
    public String iniciales() {
        return inicialesDe(nombre);
    }

    public static String inicialesDe(String nombre) {
        String[] partes = nombre.trim().split("\\s+");
        StringBuilder iniciales = new StringBuilder();
        for (int i = 0; i < partes.length && iniciales.length() < 2; i++) {
            iniciales.append(Character.toUpperCase(partes[i].charAt(0)));
        }
        return iniciales.toString();
    }
}
