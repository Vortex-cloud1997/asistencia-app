package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.puerto.entrada.IniciarSesionCasoDeUso;
import com.asistencia.dominio.modelo.Empleado;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeIn;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityScheme;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api")
@Tag(name = "Sesión", description = "Ingreso del empleado desde su celular")
@SecurityScheme(securitySchemeName = SesionRecurso.ESQUEMA, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE, apiKeyName = Sesiones.COOKIE,
        description = "Cookie `sesion` firmada (HMAC-SHA256). La deja `POST /api/login`; en Swagger se envía sola después de hacer login.")
public class SesionRecurso {

    static final String ESQUEMA = "sesionEmpleado";

    private final IniciarSesionCasoDeUso iniciarSesion;
    private final Sesiones sesiones;

    public SesionRecurso(IniciarSesionCasoDeUso iniciarSesion, Sesiones sesiones) {
        this.iniciarSesion = iniciarSesion;
        this.sesiones = sesiones;
    }

    @Schema(name = "LoginPeticion")
    public record LoginPeticion(
            @Schema(description = "Código público de la empresa (el del enlace)", example = "demo") String empresa,
            @Schema(description = "Código de empleado", example = "0142") String codigo,
            @Schema(description = "PIN de 4 dígitos", example = "1234") String pin) {
    }

    /** El frontend guarda el perfil para mostrarlo; la sesión va en la cookie. */
    @Schema(name = "Perfil", description = "Datos para mostrar en la credencial del empleado")
    public record Perfil(
            @Schema(example = "María Fernanda López") String nombre,
            @Schema(example = "MF") String iniciales,
            @Schema(example = "Asistente contable") String cargo,
            @Schema(example = "0142") String codigo) {
    }

    @POST
    @Path("/login")
    @Operation(summary = "Iniciar sesión",
            description = "Valida código y PIN dentro de la empresa indicada. Responde el perfil y deja la cookie `sesion` (HttpOnly, SameSite=Strict). "
                    + "No revisa la red: se puede ingresar desde cualquier lado.")
    @APIResponse(responseCode = "200", description = "Sesión iniciada",
            content = @Content(schema = @Schema(implementation = Perfil.class)))
    @APIResponse(responseCode = "401", description = "Empresa, código o PIN incorrectos, o empleado inactivo (mismo error a propósito)",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    public Response login(LoginPeticion peticion) {
        Empleado empleado = iniciarSesion.iniciar(peticion.empresa(), peticion.codigo(), peticion.pin());
        return Response.ok(new Perfil(empleado.nombre(), empleado.iniciales(), empleado.cargo(), empleado.codigo()))
                .cookie(cookie(sesiones.crear(empleado.id()), (int) sesiones.segundosDeVida()))
                .build();
    }

    @POST
    @Path("/salir")
    @Operation(summary = "Cerrar sesión", description = "Borra la cookie `sesion` del navegador.")
    @APIResponse(responseCode = "204", description = "Sesión cerrada")
    public Response salir() {
        return Response.noContent().cookie(cookie("", 0)).build();   // maxAge 0 = el navegador la borra
    }

    private NewCookie cookie(String valor, int maxAge) {
        return new NewCookie.Builder(Sesiones.COOKIE)
                .value(valor)
                .path("/")
                .httpOnly(true)                       // el JavaScript de la página no la puede leer
                .secure(sesiones.cookieSegura())      // solo por HTTPS (salvo en dev)
                .sameSite(NewCookie.SameSite.STRICT)  // mitiga CSRF
                .maxAge(maxAge)
                .build();
    }
}
