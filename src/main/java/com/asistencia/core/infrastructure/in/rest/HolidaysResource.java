package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.ManageHolidaysUseCase.HolidayView;
import com.asistencia.core.application.port.in.ManageHolidaysUseCase.HolidayYear;
import com.asistencia.core.application.port.in.ManageHolidaysUseCase.ImportResult;
import com.asistencia.core.application.port.in.ManageHolidaysUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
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

import java.time.Clock;
import java.time.LocalDate;

/**
 * Feriados de la empresa de la sesión. Los ven todos los roles (el reporte los muestra); los cambia solo la ADMIN.
 * Valen hacia atrás y cada cambio queda en la bitácora.
 */
@Path("/api/admin/company/holidays")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Feriados", description = "Feriados de la empresa, copiados de la lista nacional y ajustados")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class HolidaysResource {

    private final ManageHolidaysUseCase feriados;
    private final CurrentAdministratorHolder sesion;
    private final AttendanceRules reglas;
    private final Clock reloj;

    public HolidaysResource(ManageHolidaysUseCase feriados, CurrentAdministratorHolder sesion, AttendanceRules reglas,
                            Clock reloj) {
        this.feriados = feriados;
        this.sesion = sesion;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    public record HolidayRequest(@Schema(example = "2027-11-03") LocalDate date,
                                 @Schema(example = "Independencia de Cuenca") String name) {
    }

    @GET
    @RequiresPermission(Permission.REPORT_READ)
    @Operation(summary = "Feriados del año", description = "Por fecha. `templateAvailable` dice si hay lista nacional "
            + "cargada para ese año (para ofrecer «Cargar feriados nacionales»).")
    @APIResponse(responseCode = "200", description = "Feriados del año",
            content = @Content(schema = @Schema(implementation = HolidayYear.class)))
    public HolidayYear list(@Parameter(description = "Año; sin él, el actual", example = "2027")
                            @QueryParam("year") Integer year) {
        return feriados.delAnio(sesion.actual().companyId(), year != null ? year : anioActual());
    }

    @POST
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Agregar un feriado", description = "Puede ser una fecha pasada: ese día deja de contar ausencias.")
    @APIResponse(responseCode = "201", description = "Feriado agregado",
            content = @Content(schema = @Schema(implementation = HolidayView.class)))
    @APIResponse(responseCode = "400", description = "Sin fecha o sin nombre",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "Ya hay un feriado en esa fecha",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response add(HolidayRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        HolidayView creado = feriados.agregar(yo.companyId(), request == null ? null : request.date(),
                request == null ? null : request.name(), yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d agregó el feriado %d", yo.id(), creado.id());
        return Response.status(Response.Status.CREATED).entity(creado).build();
    }

    @PUT
    @Path("/{id}")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Cambiar un feriado", description = "Fecha o nombre (por ejemplo, un traslado por decreto).")
    @APIResponse(responseCode = "200", description = "Feriado guardado",
            content = @Content(schema = @Schema(implementation = HolidayView.class)))
    @APIResponse(responseCode = "404", description = "Feriado no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Ya hay otro feriado en esa fecha")
    @Audited
    public HolidayView update(@PathParam("id") Long id, HolidayRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        HolidayView guardado = feriados.cambiar(yo.companyId(), id, request == null ? null : request.date(),
                request == null ? null : request.name(), yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d cambió el feriado %d", yo.id(), id);
        return guardado;
    }

    @DELETE
    @Path("/{id}")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Quitar un feriado", description = "Ese día vuelve a ser laborable (si el horario lo dice).")
    @APIResponse(responseCode = "204", description = "Feriado quitado")
    @APIResponse(responseCode = "404", description = "Feriado no encontrado en la empresa")
    @Audited
    public Response remove(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        feriados.quitar(yo.companyId(), id, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d quitó el feriado %d", yo.id(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/import")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Cargar los feriados nacionales del año",
            description = "Copia la lista que mantiene el operador. Las fechas que la empresa ya tiene no se tocan, así "
                    + "que se puede repetir sin duplicar.")
    @APIResponse(responseCode = "200", description = "Cuántos se agregaron y cuántos ya estaban",
            content = @Content(schema = @Schema(implementation = ImportResult.class)))
    @APIResponse(responseCode = "404", description = "No hay lista nacional cargada para ese año",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public ImportResult importTemplate(@Parameter(description = "Año", example = "2027") @QueryParam("year") Integer year,
                                       @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        ImportResult resultado = feriados.importar(yo.companyId(), year != null ? year : anioActual(), yo.comoActor(),
                ClientIp.de(http));
        Log.infof("Panel: administradora %d cargó %d feriados nacionales", yo.id(), resultado.added());
        return resultado;
    }

    private int anioActual() {
        return reglas.diaDe(reloj.instant()).getYear();
    }
}
