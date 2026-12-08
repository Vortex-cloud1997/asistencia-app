package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.puerto.entrada.GenerarTokenCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.GenerarTokenCasoDeUso.TokenEmitido;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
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
    private final CookieDeSesion cookie;

    public TokenRecurso(GenerarTokenCasoDeUso generarToken, CookieDeSesion cookie) {
        this.generarToken = generarToken;
        this.cookie = cookie;
    }

    /** El celular lo llama cada pocos segundos; cada llamada también revisa la red y renueva la sesión. */
    @POST
    @SecurityRequirement(name = SesionRecurso.ESQUEMA)
    @Operation(summary = "Pedir un token de un solo uso",
            description = "Emite un token de vida corta (`asistencia.vigencia-token`) y guarda la IP de origen. También informa el estado de la red: "
                    + "`EN_RED` (coincide con el último latido de la tablet), `FUERA_DE_RED` (no coincide: no se emite token) "
                    + "o `SIN_REFERENCIA` (no hay latido reciente: se emite igual y decide la validación). "
                    + "Cuenta como actividad de la sesión.")
    @APIResponse(responseCode = "200", description = "Token emitido (o estado FUERA_DE_RED sin token)",
            content = @Content(schema = @Schema(implementation = TokenEmitido.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    @APIResponse(responseCode = "403", description = "El empleado está desactivado",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    public Response generar(@Parameter(hidden = true) @CookieParam(CookieDeSesion.NOMBRE) String sesion,
                            @Context HttpServerRequest request) {
        TokenEmitido token = generarToken.generar(sesion, IpCliente.de(request));
        // Se reenvía la cookie para que su vencimiento acompañe a la actividad de la sesión.
        return Response.ok(token).cookie(cookie.crear(sesion)).build();
    }
}
