package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.PunchPhotoUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** Fotos de las marcaciones, una por petición: el reporte solo dice si existen. Dato personal: sin caché. */
@Path("/api/admin/punches")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel", description = "Acceso de la administradora de la empresa")
public class PunchPhotoResource {

    private final PunchPhotoUseCase fotos;
    private final CurrentAdministratorHolder administradora;

    public PunchPhotoResource(PunchPhotoUseCase fotos, CurrentAdministratorHolder administradora) {
        this.fotos = fotos;
        this.administradora = administradora;
    }

    @GET
    @RequiresPermission(Permission.PHOTO_READ)
    @Path("/{id}/photo")
    @Produces("image/jpeg")
    @Operation(summary = "Foto de una marcación", description = "Solo de la empresa de la sesión. La toma la tablet al marcar.")
    @APIResponse(responseCode = "200", description = "Foto JPEG")
    @APIResponse(responseCode = "401", description = "Sin sesión del panel",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "404", description = "Sin foto, inexistente o de otra empresa",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response photo(@PathParam("id") Long id) {
        return Response.ok(fotos.foto(administradora.actual().companyId(), id))
                .header("X-Content-Type-Options", "nosniff")
                .build();
    }
}
