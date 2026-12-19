package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.ManageRemoteWorkUseCase.RemoteWorkSummary;
import com.asistencia.core.application.port.in.ManageRemoteWorkUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.LocalDate;
import java.util.List;

/**
 * Teletrabajo por fechas de los empleados de la empresa de la sesión. Verlo, quien ve empleados; registrarlo y
 * quitarlo, solo la ADMIN (RR. HH.). Sin motivo: puede ser un dato de salud. Cada cambio queda en el log.
 */
@Path("/api/admin/remote-work")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Teletrabajo", description = "Períodos de teletrabajo por empleado")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class RemoteWorkResource {

    private final ManageRemoteWorkUseCase teletrabajo;
    private final CurrentAdministratorHolder sesion;

    public RemoteWorkResource(ManageRemoteWorkUseCase teletrabajo, CurrentAdministratorHolder sesion) {
        this.teletrabajo = teletrabajo;
        this.sesion = sesion;
    }

    public record RemoteWorkRequest(@Schema(example = "7") Long employeeId,
                                    @Schema(example = "2026-12-21") LocalDate from,
                                    @Schema(example = "2026-12-25") LocalDate to) {
    }

    @GET
    @RequiresPermission(Permission.EMPLOYEE_READ)
    @Operation(summary = "Teletrabajo de un empleado", description = "Los períodos que todavía no terminaron, por fecha.")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    public List<RemoteWorkSummary> list(@Parameter(description = "El empleado", example = "7")
                                        @QueryParam("employeeId") Long employeeId) {
        return teletrabajo.listar(sesion.actual().companyId(), employeeId);
    }

    @POST
    @RequiresPermission(Permission.REMOTE_WORK_MANAGE)
    @Operation(summary = "Registrar teletrabajo",
            description = "Desde y hasta incluidos. En esos días no se le exige estar en una sede; quien marca con tablet "
                    + "marca desde la app (foto y ubicación).")
    @APIResponse(responseCode = "201", description = "Período registrado",
            content = @Content(schema = @Schema(implementation = RemoteWorkSummary.class)))
    @APIResponse(responseCode = "400", description = "Fechas no válidas: invertidas, ya terminado o más de un año")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Se cruza con otro período suyo")
    @Audited
    public Response add(RemoteWorkRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        Long id = request == null ? null : request.employeeId();
        RemoteWorkSummary periodo = teletrabajo.agregar(yo.companyId(), id, request == null ? null : request.from(),
                request == null ? null : request.to(), yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d registró teletrabajo para el empleado %d (período %d)", yo.id(), id, periodo.id());
        return Response.status(Response.Status.CREATED).entity(periodo).build();
    }

    @DELETE
    @Path("/{periodId}")
    @RequiresPermission(Permission.REMOTE_WORK_MANAGE)
    @Operation(summary = "Quitar un período de teletrabajo", description = "Si es el de hoy, termina desde ya.")
    @APIResponse(responseCode = "204", description = "Período quitado")
    @APIResponse(responseCode = "404", description = "Período no encontrado en la empresa")
    @Audited
    public Response remove(@PathParam("periodId") Long periodId, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        teletrabajo.quitar(yo.companyId(), periodId, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d quitó el período de teletrabajo %d", yo.id(), periodId);
        return Response.noContent().build();
    }
}
