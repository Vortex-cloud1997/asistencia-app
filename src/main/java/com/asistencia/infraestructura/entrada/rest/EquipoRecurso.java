package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.puerto.entrada.RegistrarLatidoCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.ValidarMarcacionCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.ValidarMarcacionCasoDeUso.ResultadoMarcacion;
import com.asistencia.aplicacion.puerto.entrada.ValidarMarcacionCasoDeUso.SolicitudMarcacion;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Base64;
import java.util.UUID;

/** Lo que llama la tablet de la entrada. Siempre con su llave en la cabecera X-Llave-Equipo. */
@Path("/api")
public class EquipoRecurso {

    static final String CABECERA_LLAVE = "X-Llave-Equipo";
    private static final int FOTO_MAXIMA_BYTES = 200 * 1024;   // una foto de quiosco pesa ~30 KB

    private final RegistrarLatidoCasoDeUso registrarLatido;
    private final ValidarMarcacionCasoDeUso validarMarcacion;

    public EquipoRecurso(RegistrarLatidoCasoDeUso registrarLatido, ValidarMarcacionCasoDeUso validarMarcacion) {
        this.registrarLatido = registrarLatido;
        this.validarMarcacion = validarMarcacion;
    }

    /** foto = JPEG en base64 (lo que da canvas.toDataURL, sin el prefijo "data:image/jpeg;base64,"). */
    public record ValidarPeticion(UUID token, String foto) {
    }

    @POST
    @Path("/latido")
    public Response latido(@HeaderParam(CABECERA_LLAVE) String llave, @Context HttpServerRequest request) {
        registrarLatido.registrar(llave, IpCliente.de(request));
        return Response.noContent().build();
    }

    @POST
    @Path("/validar")
    public ResultadoMarcacion validar(@HeaderParam(CABECERA_LLAVE) String llave, ValidarPeticion peticion,
                                      @Context HttpServerRequest request) {
        if (peticion == null || peticion.token() == null) {
            throw error(400, "SIN_TOKEN", "Falta el código QR.");
        }
        byte[] foto = decodificarFoto(peticion.foto());
        return validarMarcacion.validar(new SolicitudMarcacion(peticion.token(), llave, IpCliente.de(request), foto));
    }

    private static byte[] decodificarFoto(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;   // sin foto se acepta: la cámara pudo fallar justo al marcar
        }
        try {
            byte[] foto = Base64.getDecoder().decode(base64);
            if (foto.length > FOTO_MAXIMA_BYTES) {
                throw error(413, "FOTO_MUY_GRANDE", "La foto supera 200 KB.");
            }
            return foto;
        } catch (IllegalArgumentException e) {
            throw error(400, "FOTO_INVALIDA", "La foto no es base64 válido.");
        }
    }

    private static WebApplicationException error(int estado, String motivo, String mensaje) {
        return new WebApplicationException(Response.status(estado).type(MediaType.APPLICATION_JSON)
                .entity(new ErrorApi(motivo, mensaje)).build());
    }
}
