package com.asistencia.mode.desk.infrastructure.in.rest;

import com.asistencia.core.infrastructure.in.rest.DeviceCookie;
import com.asistencia.core.infrastructure.in.rest.SessionCookie;
import com.asistencia.core.infrastructure.in.rest.SessionResource;
import com.asistencia.mode.desk.application.port.in.RecordDeskPunchUseCase.DeskPunchRequest;
import com.asistencia.mode.desk.application.port.in.RecordDeskPunchUseCase.DeskPunchResult;
import com.asistencia.mode.desk.application.port.in.RecordDeskPunchUseCase;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import com.asistencia.shared.infrastructure.rest.PhotoPayload;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.UUID;

/** El celular registrado marca escaneando el QR de la PC del mismo empleado (modo escritorio). */
@Path("/api/marcar")
@Tag(name = "Escritorio", description = "La PC del empleado muestra el QR que escanea su celular (modo escritorio)")
public class DeskPunchResource {

    private final RecordDeskPunchUseCase marcar;

    public DeskPunchResource(RecordDeskPunchUseCase marcar) {
        this.marcar = marcar;
    }

    @Schema(name = "MarcarPeticion")
    public record MarkRequest(
            @Schema(description = "El valor leído del QR de la PC", example = "dcc7b458-199c-4060-a68a-b06afa634b64") UUID token,
            @Schema(description = "Sin ubicación (permiso negado o sin señal) va null y cuenta como fuera de zona",
                    nullable = true, example = "-2.170998") Double latitud,
            @Schema(nullable = true, example = "-79.922359") Double longitud,
            @Schema(description = "Lo que el GPS dice que puede errar, en metros. Solo se guarda",
                    nullable = true, example = "18") Integer precisionM,
            @Schema(description = "Foto JPEG en base64, sin el prefijo `data:image/jpeg;base64,` (opcional, máx. 200 KB)",
                    nullable = true) String foto) {
    }

    @POST
    @SecurityRequirement(name = SessionResource.ESQUEMA)
    @Operation(summary = "Marcar desde el celular (modo escritorio)",
            description = "Con la sesión del celular y su cookie `dispositivo`. Valida, en orden: sesión, empleado activo y PIN "
                    + "definitivo · empresa en modo escritorio · celular registrado · token vivo de la empresa · QR de la PC "
                    + "del mismo empleado · ubicación respecto de la oficina · intervalo mínimo. Cualquier rechazo deja el "
                    + "token sin gastar. Fuera de zona (o sin ubicación) se registra con la marca `fueraDeZona`, salvo con "
                    + "`asistencia.ubicacion.fuera-de-zona=RECHAZAR`.")
    @APIResponse(responseCode = "200", description = "Marcación registrada",
            content = @Content(schema = @Schema(implementation = DeskPunchResult.class)))
    @APIResponse(responseCode = "400", description = "Coordenadas fuera de rango o foto no válida",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión del celular, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "403", description = "Celular no registrado, empleado desactivado, PIN temporal, empresa en "
            + "modo tablet o fuera de zona (con RECHAZAR)", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "Acaba de marcar: aún no pasa el intervalo mínimo",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "413", description = "La foto supera 200 KB",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "422", description = "Token inexistente, vencido, ya usado, de una sesión cerrada o de la PC "
            + "de otra persona", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public DeskPunchResult marcar(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion,
                                  @Parameter(hidden = true) @CookieParam(DeviceCookie.NOMBRE) String dispositivo,
                                  MarkRequest peticion, @Context HttpServerRequest request) {
        MarkRequest p = peticion == null ? new MarkRequest(null, null, null, null, null) : peticion;
        return marcar.marcar(new DeskPunchRequest(sesion, dispositivo, p.token(), p.latitud(), p.longitud(),
                p.precisionM(), PhotoPayload.decode(p.foto()), ClientIp.de(request)));
    }
}
