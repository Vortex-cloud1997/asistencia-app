package com.asistencia.mode.tablet.infrastructure.in.rest;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.infrastructure.in.rest.Audited;
import com.asistencia.core.infrastructure.in.rest.OperatorOnly;
import com.asistencia.core.infrastructure.in.rest.OperatorResource;
import com.asistencia.mode.tablet.application.port.in.ManageDevicesUseCase.DeviceSummary;
import com.asistencia.mode.tablet.application.port.in.ManageDevicesUseCase.RegisteredDevice;
import com.asistencia.mode.tablet.application.port.in.ManageDevicesUseCase;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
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
 * Altas de tablets del modo tablet. Comparte la ruta base y la llave del operador con {@link OperatorResource}:
 * las URLs no cambian. Cada acción queda en el log (nunca la llave).
 */
@Path("/api/operator")
@OperatorOnly
@Tag(name = "Operador", description = "Alta de empresas y tablets. Requiere la llave del operador.")
@SecurityRequirement(name = OperatorResource.SCHEME)
@APIResponse(responseCode = "401", description = "Llave de operador no válida",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class TabletOperatorResource {

    private final ManageDevicesUseCase devices;

    public TabletOperatorResource(ManageDevicesUseCase devices) {
        this.devices = devices;
    }

    /** @param siteId la sede de la tablet (GET /api/admin/sites); sin ella, la principal */
    public record DeviceRequest(@Schema(example = "Tablet entrada principal") String name,
                                @Schema(nullable = true, example = "2") Long siteId) {
    }

    @POST
    @Path("/companies/{code}/devices")
    @Operation(summary = "Registrar tablet",
            description = "Genera una llave aleatoria. Se muestra solo en esta respuesta: guárdala y configúrala en la tablet.")
    @APIResponse(responseCode = "201", description = "Tablet registrada",
            content = @Content(schema = @Schema(implementation = RegisteredDevice.class)))
    @APIResponse(responseCode = "404", description = "Empresa o sede no encontrada")
    @Audited
    public Response registerDevice(@PathParam("code") String code, DeviceRequest request,
                                   @Context HttpServerRequest http) {
        RegisteredDevice registered = devices.register(code, request == null ? null : request.name(),
                request == null ? null : request.siteId(), Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: tablet '%s' registrada en %s (id %d)", registered.name(), code, registered.id());
        return Response.status(Response.Status.CREATED).entity(registered).build();
    }

    @GET
    @Path("/companies/{code}/devices")
    @Operation(summary = "Tablets de una empresa", description = "Activas e inactivas, con su último latido. Nunca la llave.")
    @APIResponse(responseCode = "404", description = "Empresa no encontrada")
    public List<DeviceSummary> listDevices(@PathParam("code") String code) {
        return devices.list(code);
    }

    @POST
    @Path("/devices/{id}/deactivate")
    @Operation(summary = "Desactivar tablet",
            description = "Su llave deja de servir al instante; sus marcaciones se conservan.")
    @APIResponse(responseCode = "204", description = "Tablet desactivada")
    @APIResponse(responseCode = "404", description = "Equipo no encontrado")
    @Audited
    public Response deactivateDevice(@PathParam("id") Long id, @Context HttpServerRequest http) {
        devices.deactivate(id, Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: tablet %d desactivada", id);
        return Response.noContent().build();
    }
}
