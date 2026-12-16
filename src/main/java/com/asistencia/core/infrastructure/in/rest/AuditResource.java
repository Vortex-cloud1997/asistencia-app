package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AuditTrailUseCase.AuditView;
import com.asistencia.core.application.port.in.AuditTrailUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

/** El historial de cambios de la empresa de la sesión. Lo ven todos los roles; nadie lo edita. */
@Path("/api/admin/audit")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Historial de cambios", description = "Bitácora de auditoría de la empresa (solo lectura)")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class AuditResource {

    private final AuditTrailUseCase historial;
    private final CurrentAdministratorHolder sesion;

    public AuditResource(AuditTrailUseCase historial, CurrentAdministratorHolder sesion) {
        this.historial = historial;
        this.sesion = sesion;
    }

    @GET
    @RequiresPermission(Permission.AUDIT_READ)
    @Operation(summary = "Historial de cambios",
            description = "Lo más reciente primero, de a " + AuditTrailUseCase.TAMANO_PAGINA + ". `changes` trae solo "
                    + "los campos que cambiaron, con su valor antes y después.")
    @APIResponse(responseCode = "200", description = "Una página del historial")
    public List<AuditView> list(@Parameter(description = "Página, desde 0", example = "0")
                                @QueryParam("page") @DefaultValue("0") int page) {
        return historial.listar(sesion.actual().companyId(), page);
    }
}
