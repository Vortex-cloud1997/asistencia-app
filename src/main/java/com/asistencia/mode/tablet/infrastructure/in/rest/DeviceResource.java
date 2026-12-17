package com.asistencia.mode.tablet.infrastructure.in.rest;

import com.asistencia.mode.tablet.application.port.in.DescribeDeviceUseCase;
import com.asistencia.mode.tablet.application.port.in.DescribeDeviceUseCase.DeviceIdentity;
import com.asistencia.mode.tablet.application.port.in.RecordHeartbeatUseCase;
import com.asistencia.mode.tablet.application.port.in.RecordPunchUseCase.PunchRequest;
import com.asistencia.mode.tablet.application.port.in.RecordPunchUseCase.PunchResult;
import com.asistencia.mode.tablet.application.port.in.RecordPunchUseCase;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import com.asistencia.shared.infrastructure.rest.PhotoPayload;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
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

import java.util.UUID;

/** Endpoints del equipo de la entrada, autenticados con la cabecera X-Llave-Equipo. */
@Path("/api")
@Tag(name = "Tablet de la entrada", description = "Identidad, latido y validación de marcaciones. Requieren la llave del equipo.")
@SecurityScheme(securitySchemeName = DeviceResource.ESQUEMA, type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.HEADER, apiKeyName = DeviceResource.CABECERA_LLAVE,
        description = "Llave secreta de la tablet. En la base solo se guarda su huella SHA-256.")
public class DeviceResource {

    static final String ESQUEMA = "llaveEquipo";
    static final String CABECERA_LLAVE = "X-Llave-Equipo";

    private final RecordHeartbeatUseCase registrarLatido;
    private final RecordPunchUseCase validarMarcacion;
    private final DescribeDeviceUseCase describirEquipo;

    public DeviceResource(RecordHeartbeatUseCase registrarLatido, RecordPunchUseCase validarMarcacion,
                          DescribeDeviceUseCase describirEquipo) {
        this.registrarLatido = registrarLatido;
        this.validarMarcacion = validarMarcacion;
        this.describirEquipo = describirEquipo;
    }

    @Schema(name = "ValidarPeticion")
    public record ValidateRequest(
            @Schema(description = "El valor leído del QR", example = "dcc7b458-199c-4060-a68a-b06afa634b64") UUID token,
            @Schema(description = "Foto JPEG en base64, sin el prefijo `data:image/jpeg;base64,` (opcional, máx. 200 KB)",
                    nullable = true) String foto) {
    }

    @GET
    @Path("/equipo")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "De quién es la tablet",
            description = "Nombre de la empresa y de la sede, para el encabezado del quiosco. Solo lectura: no cuenta como latido.")
    @APIResponse(responseCode = "200", description = "Empresa y sede de la tablet",
            content = @Content(schema = @Schema(implementation = DeviceIdentity.class)))
    @APIResponse(responseCode = "401", description = "Llave de equipo no válida",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public DeviceIdentity equipo(@Parameter(hidden = true) @HeaderParam(CABECERA_LLAVE) String llave) {
        return describirEquipo.describir(llave);
    }

    @POST
    @Path("/latido")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Latido de la tablet",
            description = "La tablet lo llama cada 60 s. El servidor anota la IP de origen como la IP actual de la empresa.")
    @APIResponse(responseCode = "204", description = "Latido registrado")
    @APIResponse(responseCode = "401", description = "Llave de equipo no válida",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Response latido(@Parameter(hidden = true) @HeaderParam(CABECERA_LLAVE) String llave,
                           @Context HttpServerRequest request) {
        registrarLatido.registrar(llave, ClientIp.de(request));
        return Response.noContent().build();
    }

    @POST
    @Path("/validar")
    @SecurityRequirement(name = ESQUEMA)
    @Operation(summary = "Validar un QR y registrar la marcación",
            description = "Gasta el token, compara la IP del celular (guardada en el token) con la de la tablet en ese instante "
                    + "y registra ENTRADA o SALIDA: SALIDA si su última marca es una ENTRADA de hace menos de la duración "
                    + "máxima de jornada (también después de medianoche). Rechaza si el empleado está "
                    + "desactivado o marcó hace menos del intervalo mínimo. También cuenta como latido.")
    @APIResponse(responseCode = "200", description = "Marcación registrada",
            content = @Content(schema = @Schema(implementation = PunchResult.class)))
    @APIResponse(responseCode = "400", description = "Falta el token o la foto no es base64 válido",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "401", description = "Llave de equipo no válida",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "403", description = "El celular y la tablet no están en la misma red, o el empleado está desactivado",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "El empleado acaba de marcar: aún no pasa el intervalo mínimo",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "413", description = "La foto supera 200 KB",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "422", description = "Token inexistente, vencido o ya usado",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public PunchResult validar(@Parameter(hidden = true) @HeaderParam(CABECERA_LLAVE) String llave,
                                      ValidateRequest peticion, @Context HttpServerRequest request) {
        if (peticion == null || peticion.token() == null) {
            throw error(400, "SIN_TOKEN", "Falta el código QR.");
        }
        byte[] foto = PhotoPayload.decode(peticion.foto());
        return validarMarcacion.validar(new PunchRequest(peticion.token(), llave, ClientIp.de(request), foto));
    }

    private static WebApplicationException error(int estado, String motivo, String mensaje) {
        return new WebApplicationException(Response.status(estado).type(MediaType.APPLICATION_JSON)
                .entity(new ApiError(motivo, mensaje)).build());
    }
}
