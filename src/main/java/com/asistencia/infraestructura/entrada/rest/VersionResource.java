package com.asistencia.infraestructura.entrada.rest;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** El pipeline compila con el SHA corto como versión de la aplicación. */
@Path("/api/version")
@Tag(name = "Diagnóstico")
public class VersionResource {

    public record Version(String version) {
    }

    private final String version;

    public VersionResource(@ConfigProperty(name = "quarkus.application.version") String version) {
        this.version = version;
    }

    @GET
    @Operation(summary = "Versión desplegada", description = "Para soporte: identifica qué imagen está corriendo.")
    public Version version() {
        return new Version(version);
    }
}
