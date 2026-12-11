package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.core.application.port.in.CompanyBrandingUseCase;
import com.asistencia.shared.infrastructure.rest.ApiError;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/empresas")
@Tag(name = "Empresa", description = "Identidad pública para presentar el ingreso")
public class CompanyResource {

    private final CompanyBrandingUseCase branding;

    public CompanyResource(CompanyBrandingUseCase branding) {
        this.branding = branding;
    }

    @GET
    @Path("/{code}")
    @Operation(summary = "Identidad de una empresa",
            description = "Nombre, logo y color de una empresa activa. Es público y no concede acceso.")
    @APIResponse(responseCode = "200", description = "Empresa encontrada",
            content = @Content(schema = @Schema(implementation = CompanyBranding.class)))
    @APIResponse(responseCode = "404", description = "Empresa inexistente o inactiva",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public CompanyBranding branding(@PathParam("code") String code) {
        return branding.branding(code);
    }
}
