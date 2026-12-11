package com.asistencia.core.domain.model;

import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

/** Administradora de una empresa (p. ej. la contadora). Sin contraseña hasta que activa su cuenta. */
public class Administrator {

    /** Por ahora un solo rol: ve todo lo de su empresa. */
    public enum Role { ADMIN }

    public static final int CONTRASENA_MINIMA = 10;
    private static final int BCRYPT_MAXIMO_BYTES = 72;   // bcrypt ignora lo que pase de 72 bytes
    private static final Pattern CORREO = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final Long id;
    private final Long companyId;
    private final String nombre;
    private final String correo;
    private String hashContrasena;
    private final Role rol;
    private boolean activa;
    private final Instant creadaEn;

    public Administrator(Long id, Long companyId, String nombre, String correo, String hashContrasena, Role rol,
                         boolean activa, Instant creadaEn) {
        this.id = id;
        this.companyId = companyId;
        this.nombre = nombre;
        this.correo = correo;
        this.hashContrasena = hashContrasena;
        this.rol = rol;
        this.activa = activa;
        this.creadaEn = creadaEn;
    }

    public static Administrator nueva(Long companyId, String nombre, String correo, Instant ahora) {
        String correoNormalizado = normalizarCorreo(correo);
        boolean valida = nombre != null && !nombre.isBlank() && nombre.length() <= 120
                && correoNormalizado.length() <= 254 && CORREO.matcher(correoNormalizado).matches();
        if (!valida) {
            throw new AttendanceException(Reason.DATOS_NO_VALIDOS);
        }
        return new Administrator(null, companyId, nombre.strip(), correoNormalizado, null, Role.ADMIN, true, ahora);
    }

    /** El correo se compara sin mayúsculas ni espacios: «Ana@Empresa.com » es la misma cuenta. */
    public static String normalizarCorreo(String correo) {
        return correo == null ? "" : correo.strip().toLowerCase(Locale.ROOT);
    }

    public static void exigirContrasenaValida(String contrasena) {
        if (contrasena == null || contrasena.length() < CONTRASENA_MINIMA
                || contrasena.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAXIMO_BYTES) {
            throw new AttendanceException(Reason.CONTRASENA_NO_VALIDA);
        }
    }

    public boolean estaActivada() {
        return hashContrasena != null;
    }

    public boolean puedeIngresar() {
        return activa && estaActivada();
    }

    public void definirContrasena(String hash) {
        this.hashContrasena = hash;
    }

    public void desactivar() {
        this.activa = false;
    }

    public Long id() { return id; }
    public Long companyId() { return companyId; }
    public String nombre() { return nombre; }
    public String correo() { return correo; }
    public String hashContrasena() { return hashContrasena; }
    public Role rol() { return rol; }
    public boolean activa() { return activa; }
    public Instant creadaEn() { return creadaEn; }
}
