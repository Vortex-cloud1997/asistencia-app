package com.asistencia.mode.desk.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.core.infrastructure.in.rest.AdminOnly;
import com.asistencia.core.infrastructure.in.rest.AdminResource;
import com.asistencia.core.infrastructure.in.rest.Audited;
import com.asistencia.core.infrastructure.in.rest.CurrentAdministratorHolder;
import com.asistencia.core.infrastructure.in.rest.RequiresPermission;
import com.asistencia.mode.desk.application.port.in.ConfigureDeskModeUseCase.PunchSettings;
import com.asistencia.mode.desk.application.port.in.ConfigureDeskModeUseCase;
import com.asistencia.mode.desk.infrastructure.in.rest.DeskOperatorResource.DeskSettingsRequest;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/**
 * Panel: la ADMIN configura cómo marca su empresa, sin pasar por el operador. La empresa sale de la sesión.
 * Cada acción queda en el log con la administradora que la hizo (nunca las coordenadas).
 */
@Path("/api/admin/company")
@AdminOnly
@RequiresPermission(Permission.COMPANY_SETTINGS)
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Configuración", description = "Modo de marcación de la empresa de la sesión")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no permite configurar la empresa",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class DeskSettingsResource {

    private final ConfigureDeskModeUseCase modoEscritorio;
    private final CurrentAdministratorHolder sesion;

    public DeskSettingsResource(ConfigureDeskModeUseCase modoEscritorio, CurrentAdministratorHolder sesion) {
        this.modoEscritorio = modoEscritorio;
        this.sesion = sesion;
    }

    @GET
    @Path("/punch-settings")
    @Operation(summary = "Cómo marca la empresa", description = "Modo (TABLET o DESK) y, en el modo escritorio, la ubicación de la oficina.")
    @APIResponse(responseCode = "200", description = "Ajustes actuales",
            content = @Content(schema = @Schema(implementation = PunchSettings.class)))
    public PunchSettings get() {
        return modoEscritorio.ajustes(codigoEmpresa());
    }

    @PUT
    @Path("/desk-settings")
    @Operation(summary = "Activar el modo escritorio",
            description = "Con la ubicación elegida en el mapa. Si ya estaba activo, cambia la ubicación o el radio.")
    @APIResponse(responseCode = "200", description = "Modo escritorio activo",
            content = @Content(schema = @Schema(implementation = PunchSettings.class)))
    @APIResponse(responseCode = "400", description = "Falta un dato o está fuera de rango")
    @Audited
    public PunchSettings activate(DeskSettingsRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        modoEscritorio.activar(yo.empresa().code(), request == null ? null : request.latitude(),
                request == null ? null : request.longitude(), request == null ? null : request.radiusM(),
                yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d activó el modo escritorio", yo.id());
        return modoEscritorio.ajustes(yo.empresa().code());
    }

    @DELETE
    @Path("/desk-settings")
    @Operation(summary = "Volver al modo tablet", description = "Se descarta la ubicación de la oficina.")
    @APIResponse(responseCode = "204", description = "Modo tablet activo")
    @Audited
    public Response deactivate(@Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        modoEscritorio.desactivar(yo.empresa().code(), yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d volvió al modo tablet", yo.id());
        return Response.noContent().build();
    }

    private String codigoEmpresa() {
        return sesion.actual().empresa().code();
    }
}
