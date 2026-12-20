package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.CompanyBrandingUseCase;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Una plantilla común; la URL de inicio conserva la empresa incluso con almacenamiento nuevo en iPhone. */
@Path("/app.webmanifest")
@Singleton
public class AppManifestResource {

    private final CompanyBrandingUseCase empresas;
    private final ObjectNode plantilla;

    public AppManifestResource(CompanyBrandingUseCase empresas, ObjectMapper json) {
        this.empresas = empresas;
        try (InputStream recurso = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("META-INF/resources/manifest.json")) {
            if (recurso == null) throw new IllegalStateException("Falta la plantilla del manifiesto");
            this.plantilla = (ObjectNode) json.readTree(recurso);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GET
    @Produces("application/manifest+json")
    public Response manifest(@QueryParam("empresa") String codigo) {
        // La misma validación pública que el ingreso: una empresa inexistente o inactiva da 404.
        String empresa = empresas.branding(codigo).code();
        ObjectNode manifiesto = plantilla.deepCopy();
        // Relativo al manifiesto: respeta cualquier quarkus.http.root-path, también la raíz.
        manifiesto.put("start_url", "./?empresa=" + URLEncoder.encode(empresa, StandardCharsets.UTF_8));
        // id, scope e iconos siguen siendo los de MarcaQR. No crea otra app ni otro service worker.
        return Response.ok(manifiesto.toString())
                .header("Cache-Control", "no-store")
                .build();
    }
}
