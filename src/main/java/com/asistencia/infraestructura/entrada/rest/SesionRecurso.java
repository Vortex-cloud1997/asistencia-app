package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.puerto.entrada.CerrarSesionCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.aplicacion.puerto.entrada.CurrentSessionUseCase;
import com.asistencia.aplicacion.puerto.entrada.CurrentSessionUseCase.SessionProfile;
import com.asistencia.aplicacion.puerto.entrada.IniciarSesionCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.IniciarSesionCasoDeUso.SesionIniciada;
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

@Path("/api")
@Tag(name = "Sesión", description = "Ingreso del empleado desde su celular")
@SecurityScheme(securitySchemeName = SesionRecurso.ESQUEMA, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE, apiKeyName = CookieDeSesion.NOMBRE,
        description = "Cookie `sesion` con un valor aleatorio; la sesión vive en el servidor. La deja `POST /api/login`; "
                + "en Swagger se envía sola después de hacer login.")
public class SesionRecurso {

    static final String ESQUEMA = "sesionEmpleado";

    private final IniciarSesionCasoDeUso iniciarSesion;
    private final CerrarSesionCasoDeUso cerrarSesion;
    private final CurrentSessionUseCase sesionActual;
    private final CookieDeSesion cookie;

    public SesionRecurso(IniciarSesionCasoDeUso iniciarSesion, CerrarSesionCasoDeUso cerrarSesion,
                         CurrentSessionUseCase sesionActual, CookieDeSesion cookie) {
        this.iniciarSesion = iniciarSesion;
        this.cerrarSesion = cerrarSesion;
        this.sesionActual = sesionActual;
        this.cookie = cookie;
    }

    @Schema(name = "LoginPeticion")
    public record LoginPeticion(
            @Schema(description = "Código público de la empresa (el del enlace)", example = "demo") String empresa,
            @Schema(description = "Código de empleado", example = "0142") String codigo,
            @Schema(description = "PIN de 4 dígitos", example = "1234") String pin) {
    }

    /** No se guarda en el dispositivo: se pide al servidor con GET /api/yo. */
    @Schema(name = "Perfil", description = "Datos para mostrar en la credencial del empleado")
    public record Perfil(
            @Schema(example = "María Fernanda López") String nombre,
            @Schema(example = "MF") String iniciales,
            @Schema(example = "Asistente contable") String cargo,
            @Schema(example = "0142") String codigo,
            CompanyBranding empresa) {

        static Perfil de(SessionProfile perfil) {
            return new Perfil(perfil.empleado().nombre(), perfil.empleado().iniciales(), perfil.empleado().cargo(),
                    perfil.empleado().codigo(), perfil.empresa());
        }
    }

    @POST
    @Path("/login")
    @Operation(summary = "Iniciar sesión",
            description = "Valida código y PIN dentro de la empresa indicada. Responde el perfil y deja la cookie `sesion` (HttpOnly, SameSite=Strict). "
                    + "No revisa la red: se puede ingresar desde cualquier lado. Un ingreso válido cierra la sesión anterior "
                    + "del empleado (una sola sesión activa).")
    @APIResponse(responseCode = "200", description = "Sesión iniciada",
            content = @Content(schema = @Schema(implementation = Perfil.class)))
    @APIResponse(responseCode = "401", description = "Empresa, código o PIN incorrectos, o empleado inactivo (mismo error a propósito)",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    @APIResponse(responseCode = "429", description = "Demasiados intentos fallidos",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    public Response login(LoginPeticion peticion, @Context HttpServerRequest request) {
        SesionIniciada sesion = iniciarSesion.iniciar(peticion.empresa(), peticion.codigo(), peticion.pin(),
                IpCliente.de(request));
        return Response.ok(Perfil.de(sesionActual.current(sesion.tokenSesion())))
                .cookie(cookie.crear(sesion.tokenSesion()))
                .build();
    }

    @GET
    @Path("/yo")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Perfil de la sesión actual",
            description = "Perfil del empleado y la identidad de su empresa, según la sesión del servidor. "
                    + "No renueva la sesión.")
    @APIResponse(responseCode = "200", description = "Sesión vigente",
            content = @Content(schema = @Schema(implementation = Perfil.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    public Perfil yo(@Parameter(hidden = true) @CookieParam(CookieDeSesion.NOMBRE) String sesion) {
        return Perfil.de(sesionActual.current(sesion));
    }

    @POST
    @Path("/salir")
    @Operation(summary = "Cerrar sesión", description = "Revoca la sesión en el servidor y borra la cookie `sesion`.")
    @APIResponse(responseCode = "204", description = "Sesión cerrada")
    public Response salir(@Parameter(hidden = true) @CookieParam(CookieDeSesion.NOMBRE) String sesion) {
        cerrarSesion.cerrar(sesion);
        return Response.noContent().cookie(cookie.borrar()).build();
    }
}
