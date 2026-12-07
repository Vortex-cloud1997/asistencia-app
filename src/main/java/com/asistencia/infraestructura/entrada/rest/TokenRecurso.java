package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.puerto.entrada.GenerarTokenCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.GenerarTokenCasoDeUso.TokenEmitido;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/qr/token")
@Tag(name = "Código QR", description = "Lo que pide el celular para dibujar su QR")
public class TokenRecurso {

    private final GenerarTokenCasoDeUso generarToken;
    private final Sesiones sesiones;

    public TokenRecurso(GenerarTokenCasoDeUso generarToken, Sesiones sesiones) {
        this.generarToken = generarToken;
        this.sesiones = sesiones;
    }

    /** El celular lo llama cada pocos segundos; cada llamada también revisa la red. */
    @POST
    @SecurityRequirement(name = SesionRecurso.ESQUEMA)
    @Operation(summary = "Pedir un token de un solo uso",
            description = "Emite un token de vida corta (`asistencia.vigencia-token`) y guarda la IP de origen. También informa el estado de la red: "
                    + "`EN_RED` (coincide con el último latido de la tablet), `FUERA_DE_RED` (no coincide: no se emite token) "
                    + "o `SIN_REFERENCIA` (no hay latido reciente: se emite igual y decide la validación).")
    @APIResponse(responseCode = "200", description = "Token emitido (o estado FUERA_DE_RED sin token)",
            content = @Content(schema = @Schema(implementation = TokenEmitido.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión o sesión vencida",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    @APIResponse(responseCode = "403", description = "El empleado está desactivado (la sesión sigue abierta pero ya no sirve)",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    public TokenEmitido generar(@Parameter(hidden = true) @CookieParam(Sesiones.COOKIE) String sesion,
                                @Context HttpServerRequest request) {
        Long empleadoId = sesiones.leer(sesion).orElseThrow(() -> new WebApplicationException(
                Response.status(401).type(MediaType.APPLICATION_JSON)
                        .entity(new ErrorApi("SESION_INVALIDA", "Vuelve a iniciar sesión.")).build()));
        return generarToken.generar(empleadoId, IpCliente.de(request));
    }
}
