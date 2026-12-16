package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.LatenessUseCase.LatenessReport;
import com.asistencia.core.application.port.in.LatenessUseCase;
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

/** Atrasos de un día de la empresa de la sesión, calculados con el horario que regía ese día. */
@Path("/api/admin/lateness")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel", description = "Acceso de la administradora de la empresa")
public class LatenessResource {

    private final LatenessUseCase atrasos;
    private final CurrentAdministratorHolder administradora;
    private final AttendanceRules reglas;
    private final Clock reloj;

    public LatenessResource(LatenessUseCase atrasos, CurrentAdministratorHolder administradora, AttendanceRules reglas,
                            Clock reloj) {
        this.atrasos = atrasos;
        this.administradora = administradora;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @GET
    @RequiresPermission(Permission.REPORT_READ)
    @Operation(summary = "Atrasos de un día",
            description = "Por cada empleado que marcó ENTRADA: `minutesLate` (0 = a tiempo; null si no aplica). "
                    + "`configured` false: la empresa no tenía horario ese día. `workingDay` false: ese día no se "
                    + "trabaja. Los empleados sin control de horario vienen con `exempt` y nunca tienen atraso.")
    @APIResponse(responseCode = "200", description = "Atrasos del día",
            content = @Content(schema = @Schema(implementation = LatenessReport.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "403", description = "Su rol no lo permite",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public LatenessReport get(@Parameter(description = "Día a consultar (por defecto, hoy)", example = "2026-12-03")
                              @QueryParam("date") LocalDate fecha) {
        return atrasos.delDia(administradora.actual().companyId(),
                fecha != null ? fecha : reglas.diaDe(reloj.instant()));
    }
}
