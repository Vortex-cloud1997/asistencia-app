package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.CurrentSessionUseCase;
import com.asistencia.core.application.port.in.PrivacyNoticeUseCase;
import com.asistencia.core.application.port.in.PrivacyNoticeUseCase.EmployeeNotice;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.shared.infrastructure.rest.ApiError;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** El aviso de privacidad en la app del empleado: lo lee y toca «Entendido» antes de su primera marca. */
@Path("/api/privacidad")
@Tag(name = "Privacidad", description = "El aviso de privacidad de la empresa del empleado")
@APIResponse(responseCode = "401", description = "Sin sesión del celular, o sesión vencida, reemplazada o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class MyPrivacyResource {

    private final CurrentSessionUseCase sesionActual;
    private final PrivacyNoticeUseCase avisos;

    public MyPrivacyResource(CurrentSessionUseCase sesionActual, PrivacyNoticeUseCase avisos) {
        this.sesionActual = sesionActual;
        this.avisos = avisos;
    }

    @GET
    @SecurityRequirement(name = SessionResource.ESQUEMA)
    @Operation(summary = "El aviso de mi empresa",
            description = "Ya rellenado con los datos de la empresa. Es texto plano: la app no lo interpreta como "
                    + "HTML. `accepted` dice si ya tocó «Entendido» en esta versión.")
    @APIResponse(responseCode = "200", description = "El aviso",
            content = @Content(schema = @Schema(implementation = EmployeeNotice.class)))
    public EmployeeNotice get(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion) {
        Employee yo = sesionActual.current(sesion, Channel.MOBILE).empleado();
        return avisos.paraEmpleado(yo.companyId(), yo.id());
    }

    @POST
    @Path("/aceptar")
    @SecurityRequirement(name = SessionResource.ESQUEMA)
    @Operation(summary = "Entendido",
            description = "Se envía la `version` que se leyó. Si la empresa publicó otra mientras tanto, 409 y la "
                    + "app muestra la nueva.")
    @APIResponse(responseCode = "200", description = "Aceptado; ya puede marcar",
            content = @Content(schema = @Schema(implementation = EmployeeNotice.class)))
    @APIResponse(responseCode = "409", description = "El aviso cambió (AVISO_CAMBIO)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public EmployeeNotice accept(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion,
                                 Acceptance aceptacion) {
        Employee yo = sesionActual.current(sesion, Channel.MOBILE).empleado();
        return avisos.aceptar(yo.companyId(), yo.id(), aceptacion == null ? null : aceptacion.version());
    }

    @Schema(name = "AceptacionAviso")
    public record Acceptance(@Schema(example = "base-1") String version) {
    }
}
