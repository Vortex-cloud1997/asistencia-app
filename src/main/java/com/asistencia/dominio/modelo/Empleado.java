package com.asistencia.dominio.modelo;

/**
 * Persona que marca su asistencia.
 * Objeto de dominio puro: no sabe de JPA, REST ni Quarkus.
 */
public record Empleado(Long id, String codigo, String nombre, String cargo, String pinHash, boolean activo) {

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
