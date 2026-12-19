package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AuditTrailUseCase.AuditQuery;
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

import java.time.LocalDate;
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
                    + "los campos que cambiaron, con su valor antes y después. Filtros opcionales: acción, empleado "
                    + "afectado y fechas (con las dos, un rango de hasta " + AuditTrailUseCase.MESES_MAXIMOS + " meses).")
    @APIResponse(responseCode = "200", description = "Una página del historial")
    @APIResponse(responseCode = "400", description = "Filtro no válido: acción mal escrita o rango de fechas mayor al permitido",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<AuditView> list(@Parameter(description = "Página, desde 0", example = "0")
                                @QueryParam("page") @DefaultValue("0") int page,
                                @Parameter(description = "Código de la acción", example = "EMPLOYEE_PIN_RESET")
                                @QueryParam("action") String action,
                                @Parameter(description = "Empleado afectado", example = "7")
                                @QueryParam("employeeId") Long employeeId,
                                @Parameter(description = "Desde este día (incluido)", example = "2026-12-01")
                                @QueryParam("from") LocalDate from,
                                @Parameter(description = "Hasta este día (incluido)", example = "2026-12-31")
                                @QueryParam("to") LocalDate to) {
        return historial.listar(sesion.actual().companyId(), new AuditQuery(action, employeeId, from, to), page);
    }
}
