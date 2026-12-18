package com.asistencia.mode.desk.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.core.infrastructure.in.rest.AdminOnly;
import com.asistencia.core.infrastructure.in.rest.AdminResource;
import com.asistencia.core.infrastructure.in.rest.Audited;
import com.asistencia.core.infrastructure.in.rest.CurrentAdministratorHolder;
import com.asistencia.core.infrastructure.in.rest.RequiresPermission;
import com.asistencia.mode.desk.application.port.in.ManageMobileDevicesUseCase.RegisteredDevice;
import com.asistencia.mode.desk.application.port.in.ManageMobileDevicesUseCase;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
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
 * Panel (modo escritorio): los celulares registrados de los empleados. La empresa sale de la sesión.
 * Liberar queda en el log con la administradora que lo hizo.
 */
@Path("/api/admin/mobile-devices")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Celulares", description = "Celular registrado de cada empleado (modo escritorio)")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class MobileDevicesResource {

    private final ManageMobileDevicesUseCase celulares;
    private final CurrentAdministratorHolder sesion;

    public MobileDevicesResource(ManageMobileDevicesUseCase celulares, CurrentAdministratorHolder sesion) {
        this.celulares = celulares;
        this.sesion = sesion;
    }

    @GET
    @RequiresPermission(Permission.EMPLOYEE_READ)
    @Operation(summary = "Celulares registrados",
            description = "Un elemento por empleado con celular registrado y la fecha en que se registró. Nunca el secreto.")
    public List<RegisteredDevice> list() {
        return celulares.registrados(sesion.actual().companyId());
    }

    @DELETE
    @Path("/{employeeId}")
    @RequiresPermission(Permission.DEVICE_RELEASE)
    @Operation(summary = "Liberar el celular",
            description = "Para cuando el empleado cambia o pierde su celular: el registrado deja de servir, su sesión "
                    + "del celular se cierra y el próximo celular con el que ingrese queda registrado. "
                    + "Si no tenía celular registrado, no pasa nada.")
    @APIResponse(responseCode = "204", description = "Celular liberado (o no tenía)")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response release(@PathParam("employeeId") Long employeeId, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        if (celulares.liberar(yo.companyId(), employeeId, yo.comoActor(), ClientIp.de(http))) {
            Log.infof("Panel: administradora %d liberó el celular del empleado %d", yo.id(), employeeId);
        }
        return Response.noContent().build();
    }
}
