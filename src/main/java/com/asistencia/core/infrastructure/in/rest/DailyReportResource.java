package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.application.port.in.DailyReportUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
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

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** Reporte del día para el panel. La empresa sale de la sesión: no se puede pedir la de otra. */
@Path("/api/admin/daily-report")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel", description = "Acceso de la administradora de la empresa")
public class DailyReportResource {

    private final DailyReportUseCase consultarDia;
    private final CurrentAdministratorHolder administradora;
    private final AttendanceRules reglas;
    private final Clock reloj;

    public DailyReportResource(DailyReportUseCase consultarDia, CurrentAdministratorHolder administradora,
                               AttendanceRules reglas, Clock reloj) {
        this.consultarDia = consultarDia;
        this.administradora = administradora;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @GET
    @RequiresPermission(Permission.REPORT_READ)
    @Operation(summary = "Marcaciones de un día",
            description = "Marcaciones del día de la empresa de la sesión, en su zona horaria y en orden. Cada una dice "
                    + "su `origen` (TABLET o DESK); las del modo escritorio traen `ubicacion`: coordenadas, precisión del GPS, "
                    + "distancia a la oficina y `fueraDeZona`.")
    @APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<DailyRecord> consultar(
            @Parameter(description = "Día a consultar (por defecto, hoy)", example = "2026-12-03")
            @QueryParam("date") LocalDate fecha) {
        return consultarDia.consultar(administradora.actual().companyId(),
                fecha != null ? fecha : reglas.diaDe(reloj.instant()));
    }
}
