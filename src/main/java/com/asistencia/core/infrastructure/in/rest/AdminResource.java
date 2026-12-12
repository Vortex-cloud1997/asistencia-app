package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.AdminAccessUseCase;
import com.asistencia.core.application.port.in.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeIn;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.security.SecurityScheme;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

/** Acceso de la administradora al panel: activación, ingreso, salida y perfil. */
@Path("/api/admin")
@Tag(name = "Panel", description = "Acceso de la administradora de la empresa")
@SecurityScheme(securitySchemeName = AdminResource.SCHEME, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE, apiKeyName = AdminSessionCookie.NOMBRE,
        description = "Cookie `admin_session` con un valor aleatorio; la sesión vive en el servidor. La deja `POST /api/admin/login`.")
public class AdminResource {

    public static final String SCHEME = "adminSession";

    private final AdminAccessUseCase acceso;
    private final AdminSessionCookie cookie;
    private final CurrentAdministratorHolder administradora;

    public AdminResource(AdminAccessUseCase acceso, AdminSessionCookie cookie,
                         CurrentAdministratorHolder administradora) {
        this.acceso = acceso;
        this.cookie = cookie;
        this.administradora = administradora;
    }

    public record ActivateRequest(@Schema(description = "Token del enlace (lo que va después de #)") String token,
                                  @Schema(description = "Contraseña nueva, mínimo 10 caracteres") String password) {
    }

    public record AdminLoginRequest(@Schema(example = "contadora@empresa.com") String email, String password) {
    }

    @Schema(description = "Administradora y su empresa, según la sesión")
    public record AdminProfile(String name, String email, String role,
                               @Schema(description = "Lo que su rol permite; el panel oculta lo demás (el servidor valida siempre)")
                               List<String> permissions,
                               CompanyBranding company) {

        static AdminProfile de(CurrentAdministrator a) {
            List<String> permisos = a.rol().permisos().stream().map(Enum::name).sorted().toList();
            return new AdminProfile(a.nombre(), a.correo(), a.rol().name(), permisos, a.empresa());
        }
    }

    @POST
    @Path("/activate")
    @Operation(summary = "Activar cuenta o restablecer contraseña",
            description = "Usa el enlace de un solo uso y define la contraseña. Cierra las sesiones abiertas.")
    @APIResponse(responseCode = "204", description = "Contraseña definida")
    @APIResponse(responseCode = "400", description = "Enlace no válido o vencido, o contraseña demasiado corta",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response activate(ActivateRequest request) {
        acceso.activar(request == null ? null : request.token(), request == null ? null : request.password());
        return Response.noContent().build();
    }

    @POST
    @Path("/login")
    @Operation(summary = "Ingresar al panel", description = "Responde el perfil y deja la cookie `admin_session`.")
    @APIResponse(responseCode = "200", description = "Sesión iniciada",
            content = @Content(schema = @Schema(implementation = AdminProfile.class)))
    @APIResponse(responseCode = "401", description = "Correo o contraseña incorrectos (mismo error para todo caso)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "429", description = "Demasiados intentos fallidos",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response login(AdminLoginRequest request, @Context HttpServerRequest http) {
        String token = acceso.ingresar(request == null ? null : request.email(),
                request == null ? null : request.password(), ClientIp.de(http));
        return Response.ok(AdminProfile.de(acceso.actual(token))).cookie(cookie.crear(token)).build();
    }

    @POST
    @Path("/logout")
    @Operation(summary = "Salir del panel", description = "Revoca la sesión en el servidor y borra la cookie.")
    @APIResponse(responseCode = "204", description = "Sesión cerrada")
    public Response logout(@Parameter(hidden = true) @CookieParam(AdminSessionCookie.NOMBRE) String sesion) {
        acceso.salir(sesion);
        return Response.noContent().cookie(cookie.borrar()).build();
    }

    @GET
    @Path("/me")
    @AdminOnly
    @AnyAdminRole
    @SecurityRequirement(name = SCHEME)
    @Operation(summary = "Perfil de la sesión del panel")
    @APIResponse(responseCode = "200", description = "Sesión vigente",
            content = @Content(schema = @Schema(implementation = AdminProfile.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión, o sesión vencida o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public AdminProfile me() {
        return AdminProfile.de(administradora.actual());
    }
}
