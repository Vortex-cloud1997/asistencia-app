package com.asistencia.dominio.excepcion;

/** Rechazo de negocio. El adaptador REST traduce cada {@link Motivo} a HTTP. */
public class AsistenciaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Motivo {
        CREDENCIALES_INVALIDAS,
        TOKEN_NO_EXISTE,
        TOKEN_VENCIDO,
        TOKEN_YA_USADO,
        MARCACION_MUY_SEGUIDA,
        EMPLEADO_INACTIVO,
        EMPRESA_NO_ENCONTRADA,
        SUPERVISOR_REQUERIDO,
        FUERA_DE_RED,
        EQUIPO_NO_AUTORIZADO
    }

    private final Motivo motivo;

    public AsistenciaException(Motivo motivo) {
        super(motivo.name());
        this.motivo = motivo;
    }

    public Motivo motivo() {
        return motivo;
    }
}
