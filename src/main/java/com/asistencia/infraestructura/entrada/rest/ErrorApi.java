package com.asistencia.infraestructura.entrada.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Formato común de error: el frontend muestra {@code mensaje} y decide por {@code motivo}. */
@Schema(name = "Error", description = "Error de la API. El frontend muestra `mensaje` y decide qué hacer según `motivo`.")
public record ErrorApi(
        @Schema(description = "Código estable del error", example = "TOKEN_YA_USADO") String motivo,
        @Schema(description = "Texto listo para mostrar al usuario", example = "Este código ya se usó.") String mensaje) {
}
