package com.asistencia.domain.model;

import com.asistencia.domain.exception.AttendanceException;
import com.asistencia.domain.exception.AttendanceException.Reason;

public record Employee(Long id, Long companyId, String codigo, String nombre, String cargo, String pinHash, boolean activo) {

    /** Una sesión válida no basta: el empleado debe seguir activo. */
    public void exigirActivo() {
        if (!activo) {
            throw new AttendanceException(Reason.EMPLEADO_INACTIVO);
        }
    }

    /** "María Fernanda López" → "MF". */
    public String iniciales() {
        String[] partes = nombre.trim().split("\\s+");
        StringBuilder iniciales = new StringBuilder();
        for (int i = 0; i < partes.length && iniciales.length() < 2; i++) {
            iniciales.append(Character.toUpperCase(partes[i].charAt(0)));
        }
        return iniciales.toString();
    }
}
