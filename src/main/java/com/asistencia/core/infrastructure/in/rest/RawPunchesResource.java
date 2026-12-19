package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.RawPunchesUseCase;
import com.asistencia.core.application.port.in.RawPunchesUseCase.RawPunchQuery;
import com.asistencia.core.application.port.in.RawPunchesUseCase.RawPunchView;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.LocalDate;
import java.util.List;

/** Las marcaciones tal cual, una por fila (empresa de la sesión). El panel arma el CSV. */
@Path("/api/admin/punches")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel", description = "Acceso de la administradora de la empresa")
public class RawPunchesResource {

    private final RawPunchesUseCase crudas;
    private final CurrentAdministratorHolder administradora;

    public RawPunchesResource(RawPunchesUseCase crudas, CurrentAdministratorHolder administradora) {
        this.crudas = crudas;
        this.administradora = administradora;
    }

    @GET
    @RequiresPermission(Permission.REPORT_READ)
    @Operation(summary = "Marcaciones de un rango, una por una",
            description = "Sin cuentas: cada marca con su hora, tipo, origen, sede y, si es manual, el motivo. Sin "
                    + "coordenadas ni notas (privacidad): de la ubicación solo se dice si estaba fuera de zona. Hasta "
                    + "92 días. Por defecto solo las válidas; `includeAnnulled=true` trae también las anuladas.")
    @APIResponse(responseCode = "200", description = "Las marcas, en orden",
            content = @Content(schema = @Schema(type = SchemaType.ARRAY, implementation = RawPunchView.class)))
    @APIResponse(responseCode = "400", description = "Rango no válido (MARCACIONES_RANGO_NO_VALIDO)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "403", description = "Su rol no lo permite",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "404", description = "El empleado o la sede no son de la empresa",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<RawPunchView> list(
            @Parameter(description = "Primer día", example = "2026-12-01") @QueryParam("from") LocalDate desde,
            @Parameter(description = "Último día, incluido", example = "2026-12-18") @QueryParam("to") LocalDate hasta,
            @Parameter(description = "Solo este empleado", example = "7") @QueryParam("employeeId") Long empleado,
            @Parameter(description = "Solo las marcadas en esta sede", example = "1") @QueryParam("siteId") Long sede,
            @Parameter(description = "También las anuladas") @QueryParam("includeAnnulled") @DefaultValue("false")
            boolean anuladas) {
        return crudas.entre(administradora.actual().companyId(),
                new RawPunchQuery(desde, hasta, empleado, sede, anuladas));
    }
}
