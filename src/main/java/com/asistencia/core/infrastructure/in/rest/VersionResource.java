package com.asistencia.core.infrastructure.in.rest;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** El pipeline compila con el SHA corto como versión de la aplicación. */
@Path("/api/version")
@Tag(name = "Diagnóstico")
public class VersionResource {

    /**
     * @param version SHA corto de la imagen desplegada
     * @param app     versión de la app del empleado (la {@code VERSION} de sw.js): el celular la compara con la
     *                suya para avisar si quedó desactualizado. Null mientras se retira el service worker
     */
    public record Version(String version, String app) {
    }

    private final String version;
    private final ServiceWorkerResource serviceWorker;

    public VersionResource(@ConfigProperty(name = "quarkus.application.version") String version,
                           ServiceWorkerResource serviceWorker) {
        this.version = version;
        this.serviceWorker = serviceWorker;
    }

    @GET
    @Operation(summary = "Versión desplegada", description = "Para soporte: identifica qué imagen está corriendo.")
    public Version version() {
        return new Version(version, serviceWorker.version());
    }
}
