package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.CreateCompanyUseCase.CreatedCompany;
import com.asistencia.core.application.port.in.CreateCompanyUseCase.NewCompany;
import com.asistencia.core.application.port.in.CreateCompanyUseCase;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.CreatedAdministrator;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.IssuedLink;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeIn;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.security.SecurityScheme;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/**
 * Altas que hoy no tienen panel: empresas y administradoras (las tablets están en el modo tablet). La llave del operador no da acceso a empleados
 * ni marcaciones. Cada acción queda en el log (nunca la llave).
 */
@Path("/api/operator")
@OperatorOnly
@Tag(name = "Operador", description = "Alta de empresas y tablets. Requiere la llave del operador.")
@SecurityScheme(securitySchemeName = OperatorResource.SCHEME, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.HEADER, apiKeyName = OperatorKeyFilter.KEY_HEADER,
        description = "Llave del operador. El servidor solo conoce su huella SHA-256.")
@SecurityRequirement(name = OperatorResource.SCHEME)
@APIResponse(responseCode = "401", description = "Llave de operador no válida",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class OperatorResource {

    public static final String SCHEME = "operatorKey";

    private final CreateCompanyUseCase createCompany;
    private final ManageAdministratorsUseCase administrators;

    public OperatorResource(CreateCompanyUseCase createCompany, ManageAdministratorsUseCase administrators) {
        this.createCompany = createCompany;
        this.administrators = administrators;
    }

    public record NewAdministratorRequest(@Schema(example = "Ana Contadora") String name,
                                          @Schema(example = "contadora@empresa.com") String email) {
    }

    @POST
    @Path("/companies")
    @Operation(summary = "Crear empresa",
            description = "Código en minúsculas, números y guiones (es el ?empresa= del enlace). Color opcional (#RRGGBB).")
    @APIResponse(responseCode = "201", description = "Empresa creada",
            content = @Content(schema = @Schema(implementation = CreatedCompany.class)))
    @APIResponse(responseCode = "400", description = "Datos no válidos")
    @APIResponse(responseCode = "409", description = "Ya existe una empresa con ese código")
    @Audited
    public Response createCompany(NewCompany request, @Context HttpServerRequest http) {
        CreatedCompany created = createCompany.create(request == null ? new NewCompany(null, null, null) : request,
                Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: empresa '%s' creada", created.code());
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @POST
    @Path("/companies/{code}/administrators")
    @Operation(summary = "Crear administradora",
            description = "Sin contraseña: la respuesta trae un enlace de activación de un solo uso. Entrégaselo por un "
                    + "canal de confianza; nadie más conoce la contraseña que ella defina.")
    @APIResponse(responseCode = "201", description = "Administradora creada",
            content = @Content(schema = @Schema(implementation = CreatedAdministrator.class)))
    @APIResponse(responseCode = "400", description = "Nombre o correo no válidos")
    @APIResponse(responseCode = "404", description = "Empresa no encontrada")
    @APIResponse(responseCode = "409", description = "Ya existe una administradora con ese correo")
    @Audited
    public Response createAdministrator(@PathParam("code") String code, NewAdministratorRequest request,
                                        @Context HttpServerRequest http) {
        CreatedAdministrator created = administrators.crear(code, request == null ? null : request.name(),
                request == null ? null : request.email(), Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: administradora %d creada en %s", created.id(), code);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @POST
    @Path("/administrators/{id}/access-link")
    @Operation(summary = "Nuevo enlace de acceso",
            description = "Activación si aún no tiene contraseña; restablecimiento si ya la tiene. Anula los enlaces anteriores.")
    @APIResponse(responseCode = "201", description = "Enlace emitido",
            content = @Content(schema = @Schema(implementation = IssuedLink.class)))
    @APIResponse(responseCode = "404", description = "Administradora no encontrada")
    @Audited
    public Response newAccessLink(@PathParam("id") Long id, @Context HttpServerRequest http) {
        IssuedLink link = administrators.nuevoEnlace(id, Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: enlace de acceso emitido para la administradora %d", id);
        return Response.status(Response.Status.CREATED).entity(link).build();
    }

    @POST
    @Path("/administrators/{id}/deactivate")
    @Operation(summary = "Desactivar administradora", description = "Cierra sus sesiones y anula sus enlaces.")
    @APIResponse(responseCode = "204", description = "Administradora desactivada")
    @APIResponse(responseCode = "404", description = "Administradora no encontrada")
    @Audited
    public Response deactivateAdministrator(@PathParam("id") Long id, @Context HttpServerRequest http) {
        administrators.desactivar(id, Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: administradora %d desactivada", id);
        return Response.noContent().build();
    }
}
