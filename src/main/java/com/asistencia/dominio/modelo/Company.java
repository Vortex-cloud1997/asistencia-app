package com.asistencia.dominio.modelo;

/** Empresa cliente. {@code code} es el código público del enlace (por ejemplo, ?empresa=vm). */
public record Company(Long id, String code, String name, String logoPath, String primaryColor, boolean active) {
}
