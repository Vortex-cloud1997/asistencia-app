package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.ManagePunchCorrectionsUseCase.PunchView;
import com.asistencia.core.application.port.in.ManagePunchCorrectionsUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.core.domain.model.PunchCorrection.Reason;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Corrección de marcaciones: agregar una manual (olvidó marcar) o anular una (marcó por error). Verlas: quien ve el
 * reporte; corregir: solo la ADMIN, solo el mes en curso. Nada se edita ni se borra.
 */
@Path("/api/admin/punch-corrections")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Corrección de marcaciones", description = "Marcas manuales y anulaciones, con motivo")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite, o es una autocorrección habiendo otra ADMIN",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class PunchCorrectionsResource {

    private final ManagePunchCorrectionsUseCase correcciones;
    private final CurrentAdministratorHolder sesion;

    public PunchCorrectionsResource(ManagePunchCorrectionsUseCase correcciones, CurrentAdministratorHolder sesion) {
        this.correcciones = correcciones;
        this.sesion = sesion;
    }

    public record ManualPunchRequest(@Schema(example = "7") Long employeeId,
                                     @Schema(example = "2026-12-17") LocalDate date,
                                     @Schema(example = "17:00") LocalTime time,
                                     @Schema(example = "SALIDA") PunchType type,
                                     @Schema(example = "OLVIDO") Reason reason,
                                     @Schema(nullable = true, example = "Avisó por teléfono") String note) {
    }

    public record AnnulmentRequest(@Schema(example = "120") Long punchId,
                                   @Schema(example = "MARCO_POR_ERROR") Reason reason,
                                   @Schema(nullable = true, example = "Marcó dos veces seguidas") String note) {
    }

    @GET
    @Path("/day")
    @RequiresPermission(Permission.REPORT_READ)
    @Operation(summary = "Marcas de un empleado en un día", description = "También las anuladas (tachadas), en orden.")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    public List<PunchView> day(@Parameter(description = "El empleado", example = "7") @QueryParam("employeeId") Long employeeId,
                               @Parameter(description = "El día", example = "2026-12-17") @QueryParam("date") LocalDate date) {
        return correcciones.delDia(sesion.actual().companyId(), employeeId, date);
    }

    @POST
    @Path("/manual")
    @RequiresPermission(Permission.PUNCH_CORRECT)
    @Operation(summary = "Agregar una marca manual",
            description = "La que faltó (olvidó marcar). Vale como una real: si es una ENTRADA tarde, es atraso. Solo "
                    + "días del mes en curso y nunca a futuro.")
    @APIResponse(responseCode = "201", description = "Marca agregada",
            content = @Content(schema = @Schema(implementation = PunchView.class)))
    @APIResponse(responseCode = "400", description = "Datos no válidos, fuera del mes en curso o fuera de su empleo",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response addManual(ManualPunchRequest r, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        ManualPunchRequest b = r == null ? new ManualPunchRequest(null, null, null, null, null, null) : r;
        PunchView creada = correcciones.agregar(yo.companyId(), b.employeeId(), b.date(), b.time(), b.type(), b.reason(),
                b.note(), yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d agregó la marca manual %d", yo.id(), creada.id());
        return Response.status(Response.Status.CREATED).entity(creada).build();
    }

    @POST
    @Path("/annulments")
    @RequiresPermission(Permission.PUNCH_CORRECT)
    @Operation(summary = "Anular una marca", description = "Queda tachada (se conserva) y deja de contar. Solo días "
            + "del mes en curso.")
    @APIResponse(responseCode = "204", description = "Marca anulada")
    @APIResponse(responseCode = "404", description = "Marcación no encontrada en la empresa")
    @APIResponse(responseCode = "409", description = "Ya estaba anulada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response annul(AnnulmentRequest r, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        AnnulmentRequest b = r == null ? new AnnulmentRequest(null, null, null) : r;
        correcciones.anular(yo.companyId(), b.punchId(), b.reason(), b.note(), yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d anuló la marca %d", yo.id(), b.punchId());
        return Response.noContent().build();
    }
}
