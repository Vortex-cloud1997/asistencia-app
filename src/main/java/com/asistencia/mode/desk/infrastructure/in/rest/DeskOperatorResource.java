package com.asistencia.mode.desk.infrastructure.in.rest;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.infrastructure.in.rest.Audited;
import com.asistencia.core.infrastructure.in.rest.OperatorOnly;
import com.asistencia.core.infrastructure.in.rest.OperatorResource;
import com.asistencia.mode.desk.application.port.in.ConfigureDeskModeUseCase.DeskSettings;
import com.asistencia.mode.desk.application.port.in.ConfigureDeskModeUseCase;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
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

/**
 * Modo escritorio de una empresa. Comparte la ruta base y la llave del operador con {@link OperatorResource}.
 * Cada acción queda en el log (nunca la llave ni las coordenadas).
 */
@Path("/api/operator")
@OperatorOnly
@Tag(name = "Operador", description = "Alta de empresas y tablets. Requiere la llave del operador.")
@SecurityRequirement(name = OperatorResource.SCHEME)
@APIResponse(responseCode = "401", description = "Llave de operador no válida",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class DeskOperatorResource {

    private final ConfigureDeskModeUseCase modoEscritorio;

    public DeskOperatorResource(ConfigureDeskModeUseCase modoEscritorio) {
        this.modoEscritorio = modoEscritorio;
    }

    public record DeskSettingsRequest(@Schema(example = "-2.170998") Double latitude,
                                      @Schema(example = "-79.922359") Double longitude,
                                      @Schema(description = "Radio permitido en metros (1–50000). Dentro de edificios, 100 o más.",
                                              example = "150") Integer radiusM) {
    }

    @PUT
    @Path("/companies/{code}/desk-settings")
    @Operation(summary = "Activar el modo escritorio",
            description = "La PC de cada empleado muestra el QR y su celular lo escanea con ubicación. Si la empresa ya "
                    + "estaba en este modo, cambia la ubicación de la oficina.")
    @APIResponse(responseCode = "200", description = "Modo escritorio activo",
            content = @Content(schema = @Schema(implementation = DeskSettings.class)))
    @APIResponse(responseCode = "400", description = "Falta un dato o está fuera de rango")
    @APIResponse(responseCode = "404", description = "Empresa no encontrada")
    @Audited
    public DeskSettings activate(@PathParam("code") String code, DeskSettingsRequest request,
                                 @Context HttpServerRequest http) {
        DeskSettings ajustes = modoEscritorio.activar(code, request == null ? null : request.latitude(),
                request == null ? null : request.longitude(), request == null ? null : request.radiusM(),
                Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: modo escritorio activo en %s (radio %d m)", code, ajustes.radiusM());
        return ajustes;
    }

    @GET
    @Path("/companies/{code}/desk-settings")
    @Operation(summary = "Ubicación del modo escritorio")
    @APIResponse(responseCode = "200", description = "Ubicación configurada",
            content = @Content(schema = @Schema(implementation = DeskSettings.class)))
    @APIResponse(responseCode = "404", description = "Empresa no encontrada o en modo tablet")
    public DeskSettings get(@PathParam("code") String code) {
        return modoEscritorio.consultar(code);
    }

    @DELETE
    @Path("/companies/{code}/desk-settings")
    @Operation(summary = "Volver al modo tablet", description = "Se descarta la ubicación de la oficina.")
    @APIResponse(responseCode = "204", description = "Modo tablet activo")
    @APIResponse(responseCode = "404", description = "Empresa no encontrada")
    @Audited
    public Response deactivate(@PathParam("code") String code, @Context HttpServerRequest http) {
        modoEscritorio.desactivar(code, Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: %s vuelve al modo tablet", code);
        return Response.noContent().build();
    }
}
