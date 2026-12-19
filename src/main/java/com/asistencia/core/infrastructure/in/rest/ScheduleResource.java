package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.ManageScheduleUseCase.ScheduleOverview;
import com.asistencia.core.application.port.in.ManageScheduleUseCase.ScheduleRequest;
import com.asistencia.core.application.port.in.ManageScheduleUseCase.ScheduleView;
import com.asistencia.core.application.port.in.ManageScheduleUseCase;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.DELETE;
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

/**
 * Horario de la empresa de la sesión, por versiones con fecha de inicio. Solo la ADMIN; cada cambio queda en la
 * bitácora ({@code /api/admin/audit}).
 */
@Path("/api/admin/company/schedule")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Horario de la empresa", description = "Horario por versiones (desde hoy o una fecha futura)")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class ScheduleResource {

    private final ManageScheduleUseCase horario;
    private final CurrentAdministratorHolder sesion;

    public ScheduleResource(ManageScheduleUseCase horario, CurrentAdministratorHolder sesion) {
        this.horario = horario;
        this.sesion = sesion;
    }

    @GET
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Horario actual y programados",
            description = "`current` es el que rige hoy (null si la empresa no configuró su horario: no hay atrasos). "
                    + "`upcoming`, los que empiezan después. `today` es lo mínimo para «desde».")
    @APIResponse(responseCode = "200", description = "Horario de la empresa",
            content = @Content(schema = @Schema(implementation = ScheduleOverview.class)))
    public ScheduleOverview get() {
        return horario.ver(sesion.actual().companyId());
    }

    @POST
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Programar el horario",
            description = "Rige desde `from` (hoy o una fecha futura). `days` lleva solo los días que se trabajan "
                    + "(`MONDAY`…`SUNDAY`, con `start` y `end`). Si ya hay uno con esa fecha, lo reemplaza. "
                    + "La tolerancia es de gracia: el atraso se cuenta desde que termina.")
    @APIResponse(responseCode = "200", description = "Horario programado",
            content = @Content(schema = @Schema(implementation = ScheduleView.class)))
    @APIResponse(responseCode = "400", description = "Fecha pasada, sin días, entrada igual a salida o tolerancia fuera "
            + "de 0 a 120 min", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public ScheduleView save(ScheduleRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        ScheduleView guardado = horario.programar(yo.companyId(), request, Actor.administradora(yo.id(), yo.nombre()),
                ClientIp.de(http));
        Log.infof("Panel: administradora %d programó el horario desde %s", yo.id(), guardado.from());
        return guardado;
    }

    @DELETE
    @Path("/{id}")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Cancelar un horario programado", description = "Solo uno que todavía no empieza.")
    @APIResponse(responseCode = "204", description = "Horario cancelado")
    @APIResponse(responseCode = "404", description = "Horario no encontrado en la empresa",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "Ya empezó a regir: se reemplaza con otro desde hoy",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response cancel(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        horario.cancelar(yo.companyId(), id, Actor.administradora(yo.id(), yo.nombre()), ClientIp.de(http));
        Log.infof("Panel: administradora %d canceló el horario %d", yo.id(), id);
        return Response.noContent().build();
    }
}
