package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Administradora de una empresa (p. ej. la contadora). Sin contraseña hasta que activa su cuenta. */
public class Administrator {

    /** Qué permisos trae cada rol. Los endpoints piden permisos; esta tabla es la única que los asigna. */
    public enum Role {
        /** Gerencia o auditoría: solo mira. */
        READER(EnumSet.of(Permission.REPORT_READ, Permission.PHOTO_READ, Permission.EMPLOYEE_READ,
                Permission.AUDIT_READ)),
        /** Equipo de soporte: mira y ayuda con los PIN y los celulares. */
        SUPPORT(EnumSet.of(Permission.REPORT_READ, Permission.PHOTO_READ, Permission.EMPLOYEE_READ,
                Permission.PIN_RESET, Permission.DEVICE_RELEASE, Permission.AUDIT_READ)),
        /** Recursos Humanos o contabilidad: todo lo de su empresa. */
        ADMIN(EnumSet.allOf(Permission.class));

        private final Set<Permission> permisos;

        Role(Set<Permission> permisos) {
            this.permisos = Collections.unmodifiableSet(permisos);
        }

        public boolean puede(Permission permiso) {
            return permisos.contains(permiso);
        }

        public Set<Permission> permisos() {
            return permisos;
        }

        /** Desde el texto de una petición; un valor desconocido es un dato no válido. */
        public static Role desde(String texto) {
            for (Role rol : values()) {
                if (rol.name().equals(texto)) {
                    return rol;
                }
            }
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
    }

    public static final int CONTRASENA_MINIMA = 10;
    private static final int BCRYPT_MAXIMO_BYTES = 72;   // bcrypt ignora lo que pase de 72 bytes
    private static final Pattern CORREO = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final Long id;
    private final Long companyId;
    private final String nombre;
    private final String correo;
    private String hashContrasena;
    private Role rol;
    private boolean activa;
    private final Instant creadaEn;
    /** El empleado que es esta misma persona (la contadora que también marca), o null. */
    private Long employeeId;

    public Administrator(Long id, Long companyId, String nombre, String correo, String hashContrasena, Role rol,
                         boolean activa, Instant creadaEn, Long employeeId) {
        this.employeeId = employeeId;
        this.id = id;
        this.companyId = companyId;
        this.nombre = nombre;
        this.correo = correo;
        this.hashContrasena = hashContrasena;
        this.rol = rol;
        this.activa = activa;
        this.creadaEn = creadaEn;
    }

    /** Alta por el operador: la primera administradora de una empresa siempre es ADMIN. */
    public static Administrator nueva(Long companyId, String nombre, String correo, Instant ahora) {
        return nueva(companyId, nombre, correo, Role.ADMIN, ahora);
    }

    public static Administrator nueva(Long companyId, String nombre, String correo, Role rol, Instant ahora) {
        String correoNormalizado = normalizarCorreo(correo);
        boolean valida = nombre != null && !nombre.isBlank() && nombre.length() <= 120
                && correoNormalizado.length() <= 254 && CORREO.matcher(correoNormalizado).matches();
        if (!valida) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        return new Administrator(null, companyId, nombre.strip(), correoNormalizado, null, rol, true, ahora, null);
    }

    /** El correo se compara sin mayúsculas ni espacios: «Ana@Empresa.com » es la misma cuenta. */
    public static String normalizarCorreo(String correo) {
        return correo == null ? "" : correo.strip().toLowerCase(Locale.ROOT);
    }

    public static void exigirContrasenaValida(String contrasena) {
        if (contrasena == null || contrasena.length() < CONTRASENA_MINIMA
                || contrasena.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAXIMO_BYTES) {
            throw new DomainException(CoreError.CONTRASENA_NO_VALIDA);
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

    /** Esta persona también es ese empleado (null = no marca, o no se indicó). */
    public void vincularEmpleado(Long empleado) {
        this.employeeId = empleado;
    }

    /** ¿Es la misma persona que ese empleado? (una corrección sobre sí misma es una autocorrección) */
    public boolean esElEmpleado(Long empleado) {
        return employeeId != null && employeeId.equals(empleado);
    }

    public void desactivar() {
        this.activa = false;
    }

    public void cambiarRol(Role nuevo) {
        this.rol = nuevo;
    }

    public boolean esAdministradoraActiva() {
        return activa && rol == Role.ADMIN;
    }

    public boolean puede(Permission permiso) {
        return rol.puede(permiso);
    }

    public Long id() { return id; }
    public Long companyId() { return companyId; }
    public String nombre() { return nombre; }
    public String correo() { return correo; }
    public String hashContrasena() { return hashContrasena; }
    public Role rol() { return rol; }
    public boolean activa() { return activa; }
    public Long employeeId() { return employeeId; }
    public Instant creadaEn() { return creadaEn; }
}
