package com.asistencia.dominio.modelo;

import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;

/**
 * Persona que marca su asistencia.
 * Objeto de dominio puro: no sabe de JPA, REST ni Quarkus.
 */
public record Empleado(Long id, String codigo, String nombre, String cargo, String pinHash, boolean activo) {

    /**
     * Un empleado desactivado no puede pedir códigos ni marcar, aunque tenga sesión abierta:
     * la cookie firmada demuestra quién es, no que siga autorizado hoy.
     */
    public void exigirActivo() {
        if (!activo) {
            throw new AsistenciaException(Motivo.EMPLEADO_INACTIVO);
        }
    }

    /** "María Fernanda López" → "MF". Se usa en las tarjetas de la interfaz. */
    public String iniciales() {
        String[] partes = nombre.trim().split("\\s+");
        StringBuilder iniciales = new StringBuilder();
        for (int i = 0; i < partes.length && iniciales.length() < 2; i++) {
            iniciales.append(Character.toUpperCase(partes[i].charAt(0)));
        }
        return iniciales.toString();
    }
}
