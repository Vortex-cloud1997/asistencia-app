package com.asistencia.infraestructura.entrada.rest;

/** Forma única de los errores de la API: el frontend muestra "mensaje" y decide por "motivo". */
public record ErrorApi(String motivo, String mensaje) {
}
