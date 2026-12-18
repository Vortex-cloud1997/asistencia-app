package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.AttendanceSummaryUseCase;
import com.asistencia.core.application.port.in.AttendanceSummaryUseCase.PeriodSummary;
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

/** Resumen de asistencia por empleado en un período, para la nómina (empresa de la sesión). */
@Path("/api/admin/attendance-summary")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel", description = "Acceso de la administradora de la empresa")
public class AttendanceSummaryResource {

    private final AttendanceSummaryUseCase resumen;
    private final CurrentAdministratorHolder administradora;
    private final AttendanceRules reglas;
    private final Clock reloj;

    public AttendanceSummaryResource(AttendanceSummaryUseCase resumen, CurrentAdministratorHolder administradora,
                                     AttendanceRules reglas, Clock reloj) {
        this.resumen = resumen;
        this.administradora = administradora;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @GET
    @RequiresPermission(Permission.REPORT_READ)
    @Operation(summary = "Novedades de nómina de un período",
            description = "Por cada persona que trabajó en la empresa algún día del período (también quien ya está de "
                    + "baja): `workingDays` = `attendedDays` + `justifiedDays` + `absentDays` + `pendingDays`. Un día "
                    + "laborable es uno que se trabaja según el horario, dentro de su período laboral y que no es "
                    + "feriado; un permiso aprobado lo justifica; sin marcas ni permiso es ausencia (hoy, recién al "
                    + "pasar su hora de salida). Aparte: atrasos, jornadas sin salida, días de descanso en que marcó "
                    + "(`restDaysWorked`) y minutos trabajados. Los cargos de confianza (`controlled` false) no tienen "
                    + "atrasos ni ausencias. Hasta 62 días.")
    @APIResponse(responseCode = "200", description = "Resumen del período",
            content = @Content(schema = @Schema(implementation = PeriodSummary.class)))
    @APIResponse(responseCode = "400", description = "Período no válido (PERIODO_NO_VALIDO)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "403", description = "Su rol no lo permite",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public PeriodSummary get(
            @Parameter(description = "Primer día (por defecto, el 1 del mes actual)", example = "2026-12-01")
            @QueryParam("from") LocalDate desde,
            @Parameter(description = "Último día, incluido (por defecto, hoy)", example = "2026-12-31")
            @QueryParam("to") LocalDate hasta) {
        LocalDate hoy = reglas.diaDe(reloj.instant());
        return resumen.delPeriodo(administradora.actual().companyId(),
                desde != null ? desde : hoy.withDayOfMonth(1), hasta != null ? hasta : hoy);
    }
}
