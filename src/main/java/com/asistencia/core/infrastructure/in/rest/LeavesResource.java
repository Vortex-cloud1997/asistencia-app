package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.ManageLeavesUseCase.LeaveView;
import com.asistencia.core.application.port.in.ManageLeavesUseCase;
import com.asistencia.core.domain.model.LeaveRequest.LeaveType;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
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
 * Permisos (justificaciones) de los empleados de la empresa de la sesión. Verlos: quien ve empleados; registrarlos
 * y anularlos: solo la ADMIN. Nunca se borran.
 */
@Path("/api/admin/leaves")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Permisos", description = "Vacaciones, permisos médicos y otras justificaciones por días")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class LeavesResource {

    private final ManageLeavesUseCase permisos;
    private final CurrentAdministratorHolder sesion;

    public LeavesResource(ManageLeavesUseCase permisos, CurrentAdministratorHolder sesion) {
        this.permisos = permisos;
        this.sesion = sesion;
    }

    public record LeaveRequestBody(@Schema(example = "7") Long employeeId,
                                   @Schema(example = "VACACIONES") LeaveType type,
                                   @Schema(example = "2027-01-11") LocalDate from,
                                   @Schema(example = "2027-01-22") LocalDate to,
                                   @Schema(description = "Opcional, hasta 200 caracteres. Nunca datos médicos.",
                                           nullable = true, example = "Vacaciones del período 2026") String note) {
    }

    @GET
    @RequiresPermission(Permission.EMPLOYEE_READ)
    @Operation(summary = "Permisos de un empleado",
            description = "Desde el inicio del mes pasado, por fecha, en todos sus estados (también los anulados).")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    public List<LeaveView> list(@Parameter(description = "El empleado", example = "7")
                                @QueryParam("employeeId") Long employeeId) {
        return permisos.listar(sesion.actual().companyId(), employeeId);
    }

    @POST
    @RequiresPermission(Permission.LEAVE_MANAGE)
    @Operation(summary = "Registrar un permiso",
            description = "Queda aprobado. Desde y hasta incluidos; puede ser de fechas pasadas. Esos días no cuentan "
                    + "como ausencia.")
    @APIResponse(responseCode = "201", description = "Permiso registrado",
            content = @Content(schema = @Schema(implementation = LeaveView.class)))
    @APIResponse(responseCode = "400", description = "Datos no válidos o fechas fuera de su tiempo en la empresa",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Se cruza con otro permiso suyo",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response register(LeaveRequestBody body, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        LeaveRequestBody b = body == null ? new LeaveRequestBody(null, null, null, null, null) : body;
        LeaveView creado = permisos.registrar(yo.companyId(), b.employeeId(), b.type(), b.from(), b.to(), b.note(),
                yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d registró el permiso %d del empleado %d", yo.id(), creado.id(), b.employeeId());
        return Response.status(Response.Status.CREATED).entity(creado).build();
    }

    @POST
    @Path("/{id}/cancel")
    @RequiresPermission(Permission.LEAVE_MANAGE)
    @Operation(summary = "Anular un permiso", description = "No se borra: queda anulado y esos días vuelven a contar.")
    @APIResponse(responseCode = "204", description = "Permiso anulado")
    @APIResponse(responseCode = "404", description = "Permiso no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Ya estaba anulado")
    @Audited
    public Response cancel(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        permisos.anular(yo.companyId(), id, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d anuló el permiso %d", yo.id(), id);
        return Response.noContent().build();
    }
}
