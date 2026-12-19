package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase.CreatedEmployee;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase.EmployeeSummary;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase.EmploymentPeriodView;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase.TemporaryPin;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import com.asistencia.core.application.port.in.CorrectEmploymentPeriodUseCase;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PUT;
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

import java.time.LocalDate;
import java.util.List;

/**
 * Módulo base Empleados. La empresa sale de la sesión. Cuando existan los módulos por empresa, este sigue
 * siendo base (toda empresa lo tiene). Cada acción queda en el log con la administradora que la hizo.
 */
@Path("/api/admin/employees")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Empleados", description = "Alta, baja y PIN de los empleados de la empresa de la sesión")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class EmployeesResource {

    private final ManageEmployeesUseCase empleados;
    private final CorrectEmploymentPeriodUseCase correccionPeriodo;
    private final CurrentAdministratorHolder administradora;

    public EmployeesResource(ManageEmployeesUseCase empleados, CorrectEmploymentPeriodUseCase correccionPeriodo,
                             CurrentAdministratorHolder administradora) {
        this.empleados = empleados;
        this.correccionPeriodo = correccionPeriodo;
        this.administradora = administradora;
    }

    /** @param to el último día; null si es el período abierto (sigue trabajando) */
    public record PeriodCorrectionRequest(@Schema(example = "2026-12-01") LocalDate from,
                                          @Schema(nullable = true, example = "2026-12-20") LocalDate to) {
    }

    public record NewEmployeeRequest(@Schema(example = "0150") String code,
                                     @Schema(example = "Ana Torres") String name,
                                     @Schema(example = "Cajera", nullable = true) String position,
                                     @Schema(description = "Su sede; sin ella, la principal", nullable = true,
                                             example = "2") Long siteId,
                                     @Schema(description = "Cómo marca: TABLET o DESK; sin él, la forma por defecto de "
                                             + "la empresa", nullable = true) PunchMode punchMode,
                                     @Schema(description = "Su primer día de trabajo; sin ella, hoy. De hasta un año "
                                             + "atrás o 60 días adelante", nullable = true, example = "2027-01-04")
                                     LocalDate startDate) {
    }

    @GET
    @RequiresPermission(Permission.EMPLOYEE_READ)
    @Operation(summary = "Empleados de la empresa", description = "Activos e inactivos, ordenados por código. Nunca el PIN.")
    public List<EmployeeSummary> list() {
        return empleados.listar(administradora.actual().companyId());
    }

    @GET
    @Path("/{id}/employment-periods")
    @RequiresPermission(Permission.EMPLOYEE_READ)
    @Operation(summary = "Historial laboral",
            description = "Sus períodos en la empresa, del más antiguo al más reciente. `to` es null mientras siga trabajando.")
    @APIResponse(responseCode = "200", description = "Períodos laborales")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    public List<EmploymentPeriodView> employmentPeriods(@PathParam("id") Long id) {
        return empleados.historialLaboral(administradora.actual().companyId(), id);
    }

    @PUT
    @Path("/{id}/employment-periods/{periodId}")
    @RequiresPermission(Permission.EMPLOYEE_WRITE)
    @Operation(summary = "Corregir las fechas de un período laboral",
            description = "Un error al escribir el ingreso o la baja. El período abierto sigue abierto (`to` null). "
                    + "No puede cruzarse ni quedar pegado a otro período, ni dejar fuera jornadas o permisos que "
                    + "estaban dentro (una jornada es del día de su ENTRADA). Las novedades de esos días se "
                    + "recalculan. Responde el historial corregido.")
    @APIResponse(responseCode = "200", description = "Historial laboral corregido")
    @APIResponse(responseCode = "400", description = "Fechas fuera de rango (FECHA_DE_INGRESO_NO_VALIDA o "
            + "FECHA_DE_BAJA_NO_VALIDA)", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "404", description = "Empleado o período no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Se cruza con otro período, o deja fuera jornadas o permisos",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public List<EmploymentPeriodView> correctEmploymentPeriod(@PathParam("id") Long id,
                                                              @PathParam("periodId") Long periodId,
                                                              PeriodCorrectionRequest request,
                                                              @Context HttpServerRequest http) {
        CurrentAdministrator yo = administradora.actual();
        PeriodCorrectionRequest r = request == null ? new PeriodCorrectionRequest(null, null) : request;
        return correccionPeriodo.corregir(yo.companyId(), id, periodId, r.from(), r.to(), yo.comoActor(),
                ClientIp.de(http));
    }

    @POST
    @RequiresPermission(Permission.EMPLOYEE_WRITE)
    @Operation(summary = "Dar de alta un empleado",
            description = "Responde un PIN temporal que se muestra una sola vez; el empleado lo cambia en su primer ingreso.")
    @APIResponse(responseCode = "201", description = "Empleado creado",
            content = @Content(schema = @Schema(implementation = CreatedEmployee.class)))
    @APIResponse(responseCode = "400", description = "Código (1–10 letras, números o guiones), nombre o cargo no válidos")
    @APIResponse(responseCode = "409", description = "Ya existe un empleado con ese código en la empresa")
    @Audited
    public Response create(NewEmployeeRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator admin = administradora.actual();
        CreatedEmployee creado = empleados.crear(admin.companyId(), request == null ? null : request.siteId(),
                request == null ? null : request.punchMode(),
                request == null ? null : request.code(),
                request == null ? null : request.name(), request == null ? null : request.position(),
                request == null ? null : request.startDate(), admin.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d dio de alta al empleado %d", admin.id(), creado.id());
        return Response.status(Response.Status.CREATED).entity(creado).build();
    }

    @POST
    @Path("/{id}/reset-pin")
    @RequiresPermission(Permission.PIN_RESET)
    @Operation(summary = "Restablecer PIN",
            description = "PIN temporal nuevo (una sola vez). Cierra la sesión del empleado en su celular.")
    @APIResponse(responseCode = "200", description = "PIN temporal",
            content = @Content(schema = @Schema(implementation = TemporaryPin.class)))
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    @Audited
    public TemporaryPin resetPin(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = administradora.actual();
        TemporaryPin pin = empleados.restablecerPin(yo.companyId(), id, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d restableció el PIN del empleado %d", yo.id(), id);
        return pin;
    }

    @POST
    @Path("/{id}/deactivate")
    @RequiresPermission(Permission.EMPLOYEE_WRITE)
    @Operation(summary = "Dar de baja", description = "No puede ingresar ni marcar; su sesión se cierra y su historial se "
            + "conserva. `date` es su último día de trabajo (sin ella, hoy): desde el día siguiente no cuenta como ausente.")
    @APIResponse(responseCode = "204", description = "Empleado dado de baja")
    @APIResponse(responseCode = "400", description = "Fecha futura o anterior a su ingreso",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Ya estaba de baja",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response deactivate(@PathParam("id") Long id,
                               @Parameter(description = "Último día de trabajo", example = "2026-12-18")
                               @QueryParam("date") LocalDate date,
                               @Context HttpServerRequest http) {
        CurrentAdministrator yo = administradora.actual();
        empleados.desactivar(yo.companyId(), id, date, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d dio de baja al empleado %d", yo.id(), id);
        return Response.noContent().build();
    }

    public record SiteChangeRequest(@Schema(example = "2") Long siteId) {
    }

    public record PunchModeRequest(@Schema(example = "DESK") PunchMode punchMode) {
    }

    public record AttendanceControlRequest(@Schema(description = "false = sin control de horario (cargo de confianza)",
            example = "false") Boolean controlled) {
    }

    @POST
    @Path("/{id}/punch-mode")
    @RequiresPermission(Permission.EMPLOYEE_WRITE)
    @Operation(summary = "Cambiar cómo marca",
            description = "TABLET (muestra su QR a la tablet) o DESK (escanea el QR de su PC; su sede necesita ubicación). "
                    + "Al pasar a TABLET se cierra su sesión de la PC.")
    @APIResponse(responseCode = "204", description = "Forma de marcar cambiada")
    @APIResponse(responseCode = "400", description = "Falta la forma de marcar")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "DESK con una sede sin ubicación")
    @Audited
    public Response changePunchMode(@PathParam("id") Long id, PunchModeRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = administradora.actual();
        empleados.cambiarModo(yo.companyId(), id, request == null ? null : request.punchMode(), yo.comoActor(),
                ClientIp.de(http));
        Log.infof("Panel: administradora %d cambió cómo marca el empleado %d", yo.id(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/attendance-control")
    @RequiresPermission(Permission.EMPLOYEE_WRITE)
    @Operation(summary = "Con o sin control de horario",
            description = "Sin control de horario (cargos de confianza) puede marcar o no, pero nunca genera atraso. "
                    + "Queda en la bitácora.")
    @APIResponse(responseCode = "204", description = "Cambiado (o ya estaba así)")
    @APIResponse(responseCode = "400", description = "Falta `controlled`")
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    @Audited
    public Response changeAttendanceControl(@PathParam("id") Long id, AttendanceControlRequest request,
                                            @Context HttpServerRequest http) {
        CurrentAdministrator yo = administradora.actual();
        empleados.cambiarControlHorario(yo.companyId(), id, request == null ? null : request.controlled(),
                yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d cambió el control de horario del empleado %d", yo.id(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/site")
    @RequiresPermission(Permission.EMPLOYEE_WRITE)
    @Operation(summary = "Cambiar de sede", description = "Marcar en otra sede no se rechaza: queda como «otra sede».")
    @APIResponse(responseCode = "204", description = "Sede cambiada")
    @APIResponse(responseCode = "404", description = "Empleado o sede no encontrados en la empresa")
    @APIResponse(responseCode = "409", description = "La sede está desactivada")
    @Audited
    public Response changeSite(@PathParam("id") Long id, SiteChangeRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = administradora.actual();
        empleados.cambiarSede(yo.companyId(), id, request == null ? null : request.siteId(), yo.comoActor(),
                ClientIp.de(http));
        Log.infof("Panel: administradora %d cambió de sede al empleado %d", yo.id(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/reactivate")
    @RequiresPermission(Permission.EMPLOYEE_WRITE)
    @Operation(summary = "Reactivar (reingreso)", description = "Vuelve a poder ingresar con su PIN de siempre. `date` "
            + "es su primer día de vuelta (sin ella, hoy). Si vuelve sin hueco tras su baja, se reabre el mismo período "
            + "(así se corrige una baja por error); si no, empieza uno nuevo y el tiempo fuera no cuenta como ausencia.")
    @APIResponse(responseCode = "204", description = "Empleado reactivado")
    @APIResponse(responseCode = "400", description = "Fecha fuera de rango o anterior a su ingreso anterior",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Ya estaba activo",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response reactivate(@PathParam("id") Long id,
                               @Parameter(description = "Primer día de vuelta", example = "2027-02-01")
                               @QueryParam("date") LocalDate date,
                               @Context HttpServerRequest http) {
        CurrentAdministrator yo = administradora.actual();
        empleados.reactivar(yo.companyId(), id, date, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d reactivó al empleado %d", yo.id(), id);
        return Response.noContent().build();
    }
}
