package com.asistencia.core.domain.exception;

/** Rechazo de negocio. El adaptador REST traduce cada {@link Reason} a HTTP. */
public class AttendanceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Reason {
        CREDENCIALES_INVALIDAS,
        DEMASIADOS_INTENTOS,
        SESION_INVALIDA,
        SESION_VENCIDA,
        SESION_REEMPLAZADA,
        SESION_REVOCADA,
        TOKEN_DE_SESION_CERRADA,
        TOKEN_NO_EXISTE,
        TOKEN_VENCIDO,
        TOKEN_YA_USADO,
        MARCACION_MUY_SEGUIDA,
        EMPLEADO_INACTIVO,
        EMPRESA_NO_ENCONTRADA,
        FUERA_DE_RED,
        EQUIPO_NO_AUTORIZADO,
        EQUIPO_NO_ENCONTRADO,
        EMPRESA_YA_EXISTE,
        OPERADOR_NO_AUTORIZADO,
        DATOS_NO_VALIDOS,
        ACCESO_INVALIDO,
        ENLACE_NO_VALIDO,
        CONTRASENA_NO_VALIDA,
        CORREO_YA_REGISTRADO,
        ADMINISTRADOR_NO_ENCONTRADO,
        PIN_TEMPORAL,
        PIN_NO_VALIDO,
        PIN_YA_DEFINIDO,
        CODIGO_YA_REGISTRADO,
        EMPLEADO_NO_ENCONTRADO,
        FOTO_NO_ENCONTRADA
    }

    private final Reason motivo;

    public AttendanceException(Reason motivo) {
        super(motivo.name());
        this.motivo = motivo;
    }

    public Reason motivo() {
        return motivo;
    }
}
