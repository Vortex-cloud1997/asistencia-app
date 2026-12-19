package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.ManageSitesUseCase.SiteSummary;
import com.asistencia.core.application.port.in.ManageSitesUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

/**
 * Sedes de la empresa de la sesión. Verlas lo necesita quien administra empleados (para elegir su sede);
 * cambiarlas, quien configura la empresa. Cada cambio queda en el log con la administradora que lo hizo.
 */
@Path("/api/admin/sites")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Sedes", description = "Oficinas de la empresa de la sesión, con su ubicación y su radio")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class SitesResource {

    private final ManageSitesUseCase sedes;
    private final CurrentAdministratorHolder sesion;

    public SitesResource(ManageSitesUseCase sedes, CurrentAdministratorHolder sesion) {
        this.sedes = sedes;
        this.sesion = sesion;
    }

    /** latitude, longitude y radiusM: las tres o ninguna (una sede que solo usa tablets no necesita ubicación). */
    public record SiteRequest(@Schema(example = "Oficina sur") String name,
                              @Schema(nullable = true, example = "-2.170998") Double latitude,
                              @Schema(nullable = true, example = "-79.922359") Double longitude,
                              @Schema(nullable = true, example = "150") Integer radiusM) {
    }

    @GET
    @RequiresPermission(Permission.EMPLOYEE_READ)
    @Operation(summary = "Sedes de la empresa", description = "La principal primero; incluye las desactivadas.")
    public List<SiteSummary> list() {
        return sedes.listar(sesion.actual().companyId());
    }

    @POST
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Agregar una sede")
    @APIResponse(responseCode = "201", description = "Sede creada",
            content = @Content(schema = @Schema(implementation = SiteSummary.class)))
    @APIResponse(responseCode = "400", description = "Nombre vacío o ubicación incompleta o fuera de rango")
    @APIResponse(responseCode = "409", description = "Ya existe una sede con ese nombre")
    @Audited
    public Response create(SiteRequest request, @Context HttpServerRequest http) {
        SiteRequest r = request == null ? new SiteRequest(null, null, null, null) : request;
        CurrentAdministrator yo = sesion.actual();
        SiteSummary creada = sedes.crear(yo.companyId(), r.name(), r.latitude(), r.longitude(), r.radiusM(),
                yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d creó la sede %d", yo.id(), creada.id());
        return Response.status(Response.Status.CREATED).entity(creada).build();
    }

    @PUT
    @Path("/{id}")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Cambiar nombre o ubicación de una sede")
    @APIResponse(responseCode = "200", description = "Sede actualizada",
            content = @Content(schema = @Schema(implementation = SiteSummary.class)))
    @APIResponse(responseCode = "400", description = "Nombre vacío o ubicación incompleta o fuera de rango")
    @APIResponse(responseCode = "404", description = "Sede no encontrada en la empresa")
    @APIResponse(responseCode = "409", description = "Nombre repetido, o la principal sin ubicación en el modo escritorio")
    @Audited
    public SiteSummary update(@PathParam("id") Long id, SiteRequest request, @Context HttpServerRequest http) {
        SiteRequest r = request == null ? new SiteRequest(null, null, null, null) : request;
        CurrentAdministrator yo = sesion.actual();
        SiteSummary sede = sedes.actualizar(yo.companyId(), id, r.name(), r.latitude(), r.longitude(), r.radiusM(),
                yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d cambió la sede %d", yo.id(), id);
        return sede;
    }

    @POST
    @Path("/{id}/deactivate")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Desactivar una sede", description = "Deja de contar para ubicar las marcaciones; su historial se conserva.")
    @APIResponse(responseCode = "204", description = "Sede desactivada")
    @APIResponse(responseCode = "404", description = "Sede no encontrada en la empresa")
    @APIResponse(responseCode = "409", description = "Es la principal o tiene empleados activos")
    @Audited
    public Response deactivate(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        sedes.desactivar(yo.companyId(), id, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d desactivó la sede %d", yo.id(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/reactivate")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Reactivar una sede")
    @APIResponse(responseCode = "204", description = "Sede reactivada")
    @APIResponse(responseCode = "404", description = "Sede no encontrada en la empresa")
    @Audited
    public Response reactivate(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        sedes.reactivar(yo.companyId(), id, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d reactivó la sede %d", yo.id(), id);
        return Response.noContent().build();
    }
}
