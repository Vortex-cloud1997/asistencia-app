package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.ChangeTemporaryPinUseCase;
import com.asistencia.core.application.port.in.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.core.application.port.in.CurrentSessionUseCase.SessionProfile;
import com.asistencia.core.application.port.in.CurrentSessionUseCase;
import com.asistencia.core.application.port.in.LoginUseCase.StartedSession;
import com.asistencia.core.application.port.in.LoginUseCase;
import com.asistencia.core.application.port.in.LogoutUseCase;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.PunchMode;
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

@Path("/api")
@Tag(name = "Sesión", description = "Ingreso del empleado desde su celular")
@SecurityScheme(securitySchemeName = SessionResource.ESQUEMA, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE, apiKeyName = SessionCookie.NOMBRE,
        description = "Cookie `sesion` con un valor aleatorio; la sesión vive en el servidor. La deja `POST /api/login`; "
                + "en Swagger se envía sola después de hacer login.")
public class SessionResource {

    public static final String ESQUEMA = "sesionEmpleado";

    private final LoginUseCase iniciarSesion;
    private final LogoutUseCase cerrarSesion;
    private final CurrentSessionUseCase sesionActual;
    private final ChangeTemporaryPinUseCase definirPin;
    private final SessionCookie cookie;
    private final DeviceCookie cookieCelular;

    public SessionResource(LoginUseCase iniciarSesion, LogoutUseCase cerrarSesion,
                           CurrentSessionUseCase sesionActual, ChangeTemporaryPinUseCase definirPin,
                           SessionCookie cookie, DeviceCookie cookieCelular) {
        this.iniciarSesion = iniciarSesion;
        this.cerrarSesion = cerrarSesion;
        this.sesionActual = sesionActual;
        this.definirPin = definirPin;
        this.cookie = cookie;
        this.cookieCelular = cookieCelular;
    }

    @Schema(name = "LoginPeticion")
    public record LoginRequest(
            @Schema(description = "Código público de la empresa (el del enlace)", example = "demo") String empresa,
            @Schema(description = "Código de empleado", example = "0142") String codigo,
            @Schema(description = "PIN de 4 dígitos", example = "1234") String pin) {
    }

    /** No se guarda en el dispositivo: se pide al servidor con GET /api/yo. */
    @Schema(name = "Perfil", description = "Datos para mostrar en la credencial del empleado")
    public record Profile(
            @Schema(example = "María Fernanda López") String nombre,
            @Schema(example = "MF") String iniciales,
            @Schema(example = "Asistente contable") String cargo,
            @Schema(example = "0142") String codigo,
            CompanyBranding empresa,
            @Schema(description = "true si ingresó con un PIN temporal: debe definir el suyo antes de ver su QR")
            boolean cambiarPin,
            @Schema(description = "Cómo marca este empleado: TABLET (el celular muestra su QR) o DESK (botón «Marcar»)")
            PunchMode modo,
            @Schema(description = "Hoy tiene teletrabajo: si marca con la tablet, marca desde la app (foto y ubicación)")
            boolean teletrabajoHoy,
            @Schema(description = "true si no aceptó la versión vigente del aviso de privacidad: la app lo muestra "
                    + "antes del QR o del «Marcar» (GET /api/privacidad)")
            boolean avisoPendiente) {

        public static Profile de(SessionProfile perfil) {
            return new Profile(perfil.empleado().nombre(), perfil.empleado().iniciales(), perfil.empleado().cargo(),
                    perfil.empleado().codigo(), perfil.empresa(), perfil.empleado().pinTemporal(),
                    perfil.empleado().modo(), perfil.teletrabajoHoy(), perfil.avisoPendiente());
        }
    }

    @Schema(name = "PinNuevo")
    public record PinChangeRequest(@Schema(description = "4 dígitos, distinto del temporal y no obvio", example = "7395")
                                   String pin) {
    }

    @POST
    @Path("/login")
    @Operation(summary = "Iniciar sesión",
            description = "Valida código y PIN dentro de la empresa indicada. Responde el perfil y deja la cookie `sesion` (HttpOnly, SameSite=Strict). "
                    + "No revisa la red: se puede ingresar desde cualquier lado. Un ingreso válido cierra la sesión anterior "
                    + "del empleado (una sola sesión activa).")
    @APIResponse(responseCode = "200", description = "Sesión iniciada",
            content = @Content(schema = @Schema(implementation = Profile.class)))
    @APIResponse(responseCode = "401", description = "Empresa, código o PIN incorrectos, o empleado inactivo (mismo error a propósito)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "429", description = "Demasiados intentos fallidos",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response login(LoginRequest peticion,
                          @Parameter(hidden = true) @CookieParam(DeviceCookie.NOMBRE) String dispositivo,
                          @Context HttpServerRequest request) {
        StartedSession sesion = iniciarSesion.iniciar(peticion.empresa(), peticion.codigo(), peticion.pin(),
                ClientIp.de(request), Channel.MOBILE, dispositivo);
        Response.ResponseBuilder respuesta = Response.ok(Profile.de(sesionActual.current(sesion.tokenSesion(), Channel.MOBILE)))
                .cookie(cookie.crear(sesion.tokenSesion()));
        if (sesion.dispositivoNuevo() != null) {
            respuesta.cookie(cookieCelular.crear(sesion.dispositivoNuevo()));   // primer ingreso: este celular queda registrado
        }
        return respuesta.build();
    }

    @GET
    @Path("/yo")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Perfil de la sesión actual",
            description = "Perfil del empleado y la identidad de su empresa, según la sesión del servidor. "
                    + "No renueva la sesión.")
    @APIResponse(responseCode = "200", description = "Sesión vigente",
            content = @Content(schema = @Schema(implementation = Profile.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Profile yo(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion) {
        return Profile.de(sesionActual.current(sesion, Channel.MOBILE));
    }

    @POST
    @Path("/pin")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Definir el PIN propio",
            description = "Solo con un PIN temporal (alta o restablecimiento desde el panel). Mientras tanto no se entrega QR.")
    @APIResponse(responseCode = "204", description = "PIN definido")
    @APIResponse(responseCode = "400", description = "PIN no válido: 4 dígitos, distinto del temporal y no obvio",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión, o sesión vencida o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "El PIN ya estaba definido",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response pin(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion,
                        PinChangeRequest peticion) {
        definirPin.definir(sesion, peticion == null ? null : peticion.pin(), Channel.MOBILE);
        return Response.noContent().build();
    }

    @POST
    @Path("/salir")
    @Operation(summary = "Cerrar sesión", description = "Revoca la sesión en el servidor y borra la cookie `sesion`.")
    @APIResponse(responseCode = "204", description = "Sesión cerrada")
    public Response salir(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion) {
        cerrarSesion.cerrar(sesion);
        return Response.noContent().cookie(cookie.borrar()).build();
    }
}
