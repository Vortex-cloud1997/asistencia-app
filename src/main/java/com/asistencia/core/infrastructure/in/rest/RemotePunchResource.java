package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.RecordRemotePunchUseCase.RemotePunchRequest;
import com.asistencia.core.application.port.in.RecordRemotePunchUseCase.RemotePunchResult;
import com.asistencia.core.application.port.in.RecordRemotePunchUseCase;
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

/** Marcar desde casa con la app, sin QR: quien marca con tablet, en sus días de teletrabajo. */
@Path("/api/teletrabajo/marcar")
@Tag(name = "Teletrabajo", description = "Marcar desde casa con la app (quien marca con tablet)")
public class RemotePunchResource {

    private final RecordRemotePunchUseCase marcar;

    public RemotePunchResource(RecordRemotePunchUseCase marcar) {
        this.marcar = marcar;
    }

    @Schema(name = "MarcarDesdeCasaPeticion")
    public record RemoteMarkRequest(
            @Schema(description = "Sin ubicación va null: se registra igual, marcada «sin ubicación»", nullable = true,
                    example = "-2.170998") Double latitud,
            @Schema(nullable = true, example = "-79.922359") Double longitud,
            @Schema(nullable = true, example = "18") Integer precisionM,
            @Schema(description = "Selfie JPEG en base64, sin el prefijo `data:` (opcional, máx. 200 KB)", nullable = true)
            String foto) {
    }

    @POST
    @SecurityRequirement(name = SessionResource.ESQUEMA)
    @Operation(summary = "Marcar desde casa",
            description = "Con la sesión del celular. Solo para quien marca con tablet y solo en un día de teletrabajo. "
                    + "Guarda la foto y la ubicación; si cae en una sede, la anota. Mismo intervalo mínimo que los otros modos.")
    @APIResponse(responseCode = "200", description = "Marcación registrada",
            content = @Content(schema = @Schema(implementation = RemotePunchResult.class)))
    @APIResponse(responseCode = "400", description = "Coordenadas fuera de rango o foto no válida",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión del celular, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "403", description = "Hoy no tiene teletrabajo, marca desde su PC, PIN temporal o inactivo",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "Acaba de marcar: aún no pasa el intervalo mínimo",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public RemotePunchResult marcar(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion,
                                    RemoteMarkRequest peticion, @Context HttpServerRequest request) {
        RemoteMarkRequest p = peticion == null ? new RemoteMarkRequest(null, null, null, null) : peticion;
        return marcar.marcar(new RemotePunchRequest(sesion, p.latitud(), p.longitud(), p.precisionM(),
                PhotoPayload.decode(p.foto()), ClientIp.de(request)));
    }
}
