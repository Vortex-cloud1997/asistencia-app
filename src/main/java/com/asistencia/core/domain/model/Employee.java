package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.util.regex.Pattern;

/**
 * Empleado de una empresa. Inmutable: cada cambio devuelve una copia.
 *
 * @param siteId      su sede (marcar en otra no se rechaza: queda «otra sede»)
 * @param modo        cómo marca: TABLET (muestra su QR a la tablet) o DESK (escanea el QR de su PC). Una sola forma
 * @param pinTemporal true mientras el PIN sea el que generó el panel; debe cambiarlo antes de marcar
 * @param controlHorario false = cargo de confianza: puede marcar o no, pero nunca genera atraso
 */
public record Employee(Long id, Long companyId, Long siteId, PunchMode modo, String codigo, String nombre,
                       String cargo, String pinHash, boolean activo, boolean pinTemporal, boolean controlHorario) {

    private static final Pattern CODIGO = Pattern.compile("[A-Za-z0-9-]{1,10}");
    private static final Pattern PIN = Pattern.compile("\\d{4}");

    /** Alta desde el panel: activo y con PIN temporal. Mismas reglas que la tabla, con un mensaje claro. */
    public static Employee nuevo(Long companyId, Long siteId, PunchMode modo, String codigo, String nombre,
                                 String cargo, String pinHash) {
        String codigoLimpio = codigo == null ? "" : codigo.strip();
        String cargoLimpio = cargo == null || cargo.isBlank() ? null : cargo.strip();
        boolean valido = modo != null && CODIGO.matcher(codigoLimpio).matches()
                && nombre != null && !nombre.isBlank() && nombre.strip().length() <= 120
                && (cargoLimpio == null || cargoLimpio.length() <= 80);
        if (!valido) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        return new Employee(null, companyId, siteId, modo, codigoLimpio, nombre.strip(), cargoLimpio, pinHash, true, true, true);
    }

    /** 4 dígitos y nada obvio: todos iguales (0000) ni seguidos (1234, 4321). */
    public static void exigirPinValido(String pin) {
        if (pin == null || !PIN.matcher(pin).matches() || esObvio(pin)) {
            throw new DomainException(CoreError.PIN_NO_VALIDO);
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
            throw new DomainException(CoreError.EMPLEADO_INACTIVO);
        }
    }

    /** Con PIN temporal no hay QR: primero debe definir el suyo. */
    public void exigirPinDefinitivo() {
        if (pinTemporal) {
            throw new DomainException(CoreError.PIN_TEMPORAL);
        }
    }

    public Employee conPinTemporal(String hash) {
        return new Employee(id, companyId, siteId, modo, codigo, nombre, cargo, hash, activo, true, controlHorario);
    }

    public Employee conPinDefinitivo(String hash) {
        return new Employee(id, companyId, siteId, modo, codigo, nombre, cargo, hash, activo, false, controlHorario);
    }

    /** Cambia de sede. */
    public Employee enSede(Long nuevaSede) {
        return new Employee(id, companyId, nuevaSede, modo, codigo, nombre, cargo, pinHash, activo, pinTemporal, controlHorario);
    }

    /** Cambia la forma de marcar. */
    public Employee conModo(PunchMode nuevo) {
        if (nuevo == null) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        return new Employee(id, companyId, siteId, nuevo, codigo, nombre, cargo, pinHash, activo, pinTemporal, controlHorario);
    }

    public boolean marcaDesdeSuPc() {
        return modo == PunchMode.DESK;
    }

    /** Con o sin control de horario (los cargos de confianza no generan atraso). */
    public Employee conControlHorario(boolean controlado) {
        return new Employee(id, companyId, siteId, modo, codigo, nombre, cargo, pinHash, activo, pinTemporal, controlado);
    }

    public Employee desactivado() {
        return new Employee(id, companyId, siteId, modo, codigo, nombre, cargo, pinHash, false, pinTemporal, controlHorario);
    }

    public Employee reactivado() {
        return new Employee(id, companyId, siteId, modo, codigo, nombre, cargo, pinHash, true, pinTemporal, controlHorario);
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
