package com.asistencia.mode.desk.infrastructure.in.rest;

import com.asistencia.core.application.port.in.ChangeTemporaryPinUseCase;
import com.asistencia.core.application.port.in.CurrentSessionUseCase;
import com.asistencia.core.application.port.in.LoginUseCase.StartedSession;
import com.asistencia.core.application.port.in.LoginUseCase;
import com.asistencia.core.application.port.in.LogoutUseCase;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.infrastructure.in.rest.SessionResource.LoginRequest;
import com.asistencia.core.infrastructure.in.rest.SessionResource.PinChangeRequest;
import com.asistencia.core.infrastructure.in.rest.SessionResource.Profile;
import com.asistencia.mode.desk.application.port.in.IssueDeskQrTokenUseCase.DeskQr;
import com.asistencia.mode.desk.application.port.in.IssueDeskQrTokenUseCase;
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

/**
 * La web de la PC del empleado (modo escritorio). Mismo código y PIN que en el celular, pero con su propia
 * sesión (cookie {@code sesion_pc}): entrar en la PC no cierra la sesión del celular.
 */
@Path("/api/escritorio")
@Tag(name = "Escritorio", description = "La PC del empleado muestra el QR que escanea su celular (modo escritorio)")
@SecurityScheme(securitySchemeName = DeskEmployeeResource.ESQUEMA, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE, apiKeyName = DeskSessionCookie.NOMBRE,
        description = "Cookie `sesion_pc`. La deja `POST /api/escritorio/login`.")
public class DeskEmployeeResource {

    static final String ESQUEMA = "sesionEscritorio";

    private final LoginUseCase iniciarSesion;
    private final CurrentSessionUseCase sesionActual;
    private final ChangeTemporaryPinUseCase definirPin;
    private final LogoutUseCase cerrarSesion;
    private final IssueDeskQrTokenUseCase generarQr;
    private final DeskSessionCookie cookie;

    public DeskEmployeeResource(LoginUseCase iniciarSesion, CurrentSessionUseCase sesionActual,
                                ChangeTemporaryPinUseCase definirPin, LogoutUseCase cerrarSesion,
                                IssueDeskQrTokenUseCase generarQr, DeskSessionCookie cookie) {
        this.iniciarSesion = iniciarSesion;
        this.sesionActual = sesionActual;
        this.definirPin = definirPin;
        this.cerrarSesion = cerrarSesion;
        this.generarQr = generarQr;
        this.cookie = cookie;
    }

    @POST
    @Path("/login")
    @Operation(summary = "Ingresar en la PC",
            description = "Código y PIN, como en el celular. Solo para empresas en el modo escritorio. Un ingreso válido "
                    + "cierra la sesión anterior de la PC (no la del celular).")
    @APIResponse(responseCode = "200", description = "Sesión iniciada",
            content = @Content(schema = @Schema(implementation = Profile.class)))
    @APIResponse(responseCode = "401", description = "Empresa, código o PIN incorrectos, empleado inactivo o empresa en modo "
            + "tablet (mismo error a propósito)", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "429", description = "Demasiados intentos fallidos",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response login(LoginRequest peticion, @Context HttpServerRequest request) {
        StartedSession sesion = iniciarSesion.iniciar(peticion == null ? null : peticion.empresa(),
                peticion == null ? null : peticion.codigo(), peticion == null ? null : peticion.pin(),
                ClientIp.de(request), Channel.DESK);
        return Response.ok(Profile.de(sesionActual.current(sesion.tokenSesion(), Channel.DESK)))
                .cookie(cookie.crear(sesion.tokenSesion()))
                .build();
    }

    @GET
    @Path("/yo")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Perfil de la sesión de la PC", description = "No renueva la sesión.")
    @APIResponse(responseCode = "200", description = "Sesión vigente",
            content = @Content(schema = @Schema(implementation = Profile.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Profile yo(@Parameter(hidden = true) @CookieParam(DeskSessionCookie.NOMBRE) String sesion) {
        return Profile.de(sesionActual.current(sesion, Channel.DESK));
    }

    @POST
    @Path("/pin")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Definir el PIN propio desde la PC", description = "Solo con un PIN temporal.")
    @APIResponse(responseCode = "204", description = "PIN definido")
    @APIResponse(responseCode = "400", description = "PIN no válido",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "El PIN ya estaba definido",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response pin(@Parameter(hidden = true) @CookieParam(DeskSessionCookie.NOMBRE) String sesion,
                        PinChangeRequest peticion) {
        definirPin.definir(sesion, peticion == null ? null : peticion.pin(), Channel.DESK);
        return Response.noContent().build();
    }

    @POST
    @Path("/qr")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Pedir el QR de la PC",
            description = "Token de un solo uso y vida corta (`asistencia.vigencia-token`). Lo escanea el celular del mismo "
                    + "empleado. Guarda la IP de la PC solo como dato. Cuenta como actividad de la sesión.")
    @APIResponse(responseCode = "200", description = "Token emitido",
            content = @Content(schema = @Schema(implementation = DeskQr.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "403", description = "Empleado desactivado, PIN temporal o empresa en modo tablet",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response qr(@Parameter(hidden = true) @CookieParam(DeskSessionCookie.NOMBRE) String sesion,
                       @Context HttpServerRequest request) {
        DeskQr qr = generarQr.generar(sesion, ClientIp.de(request));
        // Se reenvía la cookie para que su vencimiento acompañe a la actividad
        return Response.ok(qr).cookie(cookie.crear(sesion)).build();
    }

    @POST
    @Path("/salir")
    @Operation(summary = "Salir en la PC", description = "Revoca la sesión de la PC y borra la cookie `sesion_pc`.")
    @APIResponse(responseCode = "204", description = "Sesión cerrada")
    public Response salir(@Parameter(hidden = true) @CookieParam(DeskSessionCookie.NOMBRE) String sesion) {
        cerrarSesion.cerrar(sesion);
        return Response.noContent().cookie(cookie.borrar()).build();
    }
}
