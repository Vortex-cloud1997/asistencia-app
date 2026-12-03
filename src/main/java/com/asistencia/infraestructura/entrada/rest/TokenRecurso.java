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

@Path("/api/qr/token")
public class TokenRecurso {

    private final GenerarTokenCasoDeUso generarToken;
    private final Sesiones sesiones;

    public TokenRecurso(GenerarTokenCasoDeUso generarToken, Sesiones sesiones) {
        this.generarToken = generarToken;
        this.sesiones = sesiones;
    }

    /** El celular lo llama cada ~8 s (cada 5 s en naranja). Cada llamada también revisa la red. */
    @POST
    public TokenEmitido generar(@CookieParam(Sesiones.COOKIE) String sesion, @Context HttpServerRequest request) {
        Long empleadoId = sesiones.leer(sesion).orElseThrow(() -> new WebApplicationException(
                Response.status(401).type(MediaType.APPLICATION_JSON)
                        .entity(new ErrorApi("SESION_INVALIDA", "Vuelve a iniciar sesión.")).build()));
        return generarToken.generar(empleadoId, IpCliente.de(request));
    }
}
