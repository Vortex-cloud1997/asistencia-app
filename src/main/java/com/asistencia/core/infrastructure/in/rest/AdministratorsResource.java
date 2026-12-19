package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.CompanyAdministratorsUseCase.AdministratorSummary;
import com.asistencia.core.application.port.in.CompanyAdministratorsUseCase;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.CreatedAdministrator;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.IssuedLink;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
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

import java.util.List;

/**
 * Administradoras de la empresa de la sesión. Solo para el rol ADMIN (permiso ADMIN_MANAGE).
 * Cada acción queda en el log con la administradora que la hizo.
 */
@Path("/api/admin/administrators")
@AdminOnly
@RequiresPermission(Permission.ADMIN_MANAGE)
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Administradoras", description = "Roles y accesos de las administradoras de la empresa de la sesión")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no permite gestionar administradoras",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class AdministratorsResource {

    private final CompanyAdministratorsUseCase administradoras;
    private final CurrentAdministratorHolder sesion;

    public AdministratorsResource(CompanyAdministratorsUseCase administradoras, CurrentAdministratorHolder sesion) {
        this.administradoras = administradoras;
        this.sesion = sesion;
    }

    public record NewAdministratorRequest(@Schema(example = "Luis Soporte") String name,
                                          @Schema(example = "soporte@empresa.com") String email,
                                          @Schema(enumeration = {"ADMIN", "SUPPORT", "READER"}) String role) {
    }

    public record RoleRequest(@Schema(enumeration = {"ADMIN", "SUPPORT", "READER"}) String role) {
    }

    /** @param employeeId el empleado que es esta misma persona; null para quitar el vínculo */
    public record EmployeeLinkRequest(@Schema(nullable = true, example = "7") Long employeeId) {
    }

    @POST
    @Path("/{id}/employee")
    @Operation(summary = "Indicar qué empleado es esta persona",
            description = "Para quien está en el panel y además marca (por ejemplo, la contadora). Con eso, una ADMIN "
                    + "no puede corregir sus propias marcaciones si hay otra ADMIN activa. `employeeId` null lo quita.")
    @APIResponse(responseCode = "204", description = "Vínculo guardado")
    @APIResponse(responseCode = "404", description = "Persona o empleado no encontrado en la empresa")
    @APIResponse(responseCode = "409", description = "Ese empleado ya está vinculado a otra persona del panel",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public Response linkEmployee(@PathParam("id") Long id, EmployeeLinkRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        administradoras.vincularEmpleado(yo.companyId(), id, request == null ? null : request.employeeId(),
                yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d cambió el empleado vinculado a la administradora %d", yo.id(), id);
        return Response.noContent().build();
    }

    @GET
    @Operation(summary = "Administradoras de la empresa", description = "Activas e inactivas, con su rol. Nunca la contraseña.")
    public List<AdministratorSummary> list() {
        return administradoras.listar(sesion.actual().companyId());
    }

    @POST
    @Operation(summary = "Crear administradora",
            description = "Sin contraseña: la respuesta trae un enlace de activación de un solo uso (48 h).")
    @APIResponse(responseCode = "201", description = "Administradora creada",
            content = @Content(schema = @Schema(implementation = CreatedAdministrator.class)))
    @APIResponse(responseCode = "400", description = "Nombre, correo o rol no válidos")
    @APIResponse(responseCode = "409", description = "Ya existe una administradora con ese correo")
    @Audited
    public Response create(NewAdministratorRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        CreatedAdministrator creada = administradoras.crear(yo.companyId(), request == null ? null : request.name(),
                request == null ? null : request.email(), request == null ? null : request.role(), yo.comoActor(),
                ClientIp.de(http));
        Log.infof("Panel: administradora %d creó a la administradora %d", yo.id(), creada.id());
        return Response.status(Response.Status.CREATED).entity(creada).build();
    }

    @POST
    @Path("/{id}/role")
    @Operation(summary = "Cambiar el rol", description = "Toma efecto en su próxima petición. Nadie cambia su propio rol.")
    @APIResponse(responseCode = "204", description = "Rol cambiado")
    @APIResponse(responseCode = "400", description = "Rol no válido")
    @APIResponse(responseCode = "404", description = "Administradora no encontrada en la empresa")
    @APIResponse(responseCode = "409", description = "Es su propio rol, o dejaría a la empresa sin ninguna ADMIN activa")
    @Audited
    public Response changeRole(@PathParam("id") Long id, RoleRequest request, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        administradoras.cambiarRol(yo.companyId(), id, request == null ? null : request.role(), yo.comoActor(),
                ClientIp.de(http));
        Log.infof("Panel: administradora %d cambió el rol de la administradora %d a %s", yo.id(), id,
                request == null ? null : request.role());
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/deactivate")
    @Operation(summary = "Dar de baja", description = "Cierra sus sesiones y anula sus enlaces. Nadie se da de baja a sí misma.")
    @APIResponse(responseCode = "204", description = "Administradora dada de baja")
    @APIResponse(responseCode = "404", description = "Administradora no encontrada en la empresa")
    @APIResponse(responseCode = "409", description = "Es ella misma, o dejaría a la empresa sin ninguna ADMIN activa")
    @Audited
    public Response deactivate(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        administradoras.desactivar(yo.companyId(), id, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d dio de baja a la administradora %d", yo.id(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/access-link")
    @Operation(summary = "Nuevo enlace de acceso",
            description = "Activación si aún no tiene contraseña; restablecimiento si ya la tiene. Anula los anteriores.")
    @APIResponse(responseCode = "201", description = "Enlace emitido",
            content = @Content(schema = @Schema(implementation = IssuedLink.class)))
    @APIResponse(responseCode = "404", description = "Administradora no encontrada en la empresa")
    @Audited
    public Response newAccessLink(@PathParam("id") Long id, @Context HttpServerRequest http) {
        CurrentAdministrator yo = sesion.actual();
        IssuedLink enlace = administradoras.nuevoEnlace(yo.companyId(), id, yo.comoActor(), ClientIp.de(http));
        Log.infof("Panel: administradora %d emitió un enlace para la administradora %d", yo.id(), id);
        return Response.status(Response.Status.CREATED).entity(enlace).build();
    }
}
