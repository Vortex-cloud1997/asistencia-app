package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.PrivacyNoticeUseCase;
import com.asistencia.core.application.port.in.PrivacyNoticeUseCase.AckStatus;
import com.asistencia.core.application.port.in.PrivacyNoticeUseCase.NoticeSettings;
import com.asistencia.core.application.port.in.PrivacyNoticeUseCase.PublishNotice;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/**
 * El aviso de privacidad de la empresa de la sesión. Cada versión publicada queda guardada tal cual y en la bitácora;
 * al publicar una nueva, los empleados deben volver a tocar «Entendido» antes de marcar.
 */
@Path("/api/admin/privacy")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Aviso de privacidad", description = "El aviso que leen los empleados antes de marcar")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class PrivacyNoticeResource {

    private final PrivacyNoticeUseCase avisos;
    private final CurrentAdministratorHolder sesion;

    public PrivacyNoticeResource(PrivacyNoticeUseCase avisos, CurrentAdministratorHolder sesion) {
        this.avisos = avisos;
        this.sesion = sesion;
    }

    @GET
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Aviso vigente",
            description = "`byDefault` es true mientras rija la plantilla base. `text` lleva los marcadores "
                    + "{empresa}, {contacto} y {dias}; `preview` es como lo leerá el empleado. Devuelve la `version` "
                    + "que hay que enviar al publicar.")
    @APIResponse(responseCode = "200", description = "El aviso vigente",
            content = @Content(schema = @Schema(implementation = NoticeSettings.class)))
    public NoticeSettings get() {
        return avisos.configuracion(sesion.actual().companyId());
    }

    @POST
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Publicar una versión nueva",
            description = "No cambia la anterior: queda guardada para saber qué leyó cada empleado. Desde ahora "
                    + "todos los empleados de la empresa deben volver a aceptar antes de marcar.")
    @APIResponse(responseCode = "200", description = "Versión publicada",
            content = @Content(schema = @Schema(implementation = NoticeSettings.class)))
    @APIResponse(responseCode = "400", description = "Texto vacío o de más de 8000 caracteres, contacto de más de "
            + "200, o días fuera de 30–365 (AVISO_NO_VALIDO)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "Otra administradora publicó desde que se leyó (AVISO_CAMBIO)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public NoticeSettings publish(PublishNotice nueva, @Context HttpServerRequest request) {
        CurrentAdministrator yo = sesion.actual();
        PublishNotice n = nueva == null ? new PublishNotice(null, null, null, null) : nueva;
        NoticeSettings publicado = avisos.publicar(yo.companyId(), n, Actor.administradora(yo.id(), yo.nombre()),
                ClientIp.de(request));
        Log.infof("Panel: administradora %d publicó el aviso de privacidad %s", yo.id(), publicado.version());
        return publicado;
    }

    @POST
    @Path("/preview")
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @NotAudited(reason = "Solo arma la vista previa de un borrador; no guarda nada")
    @Operation(summary = "Vista previa de un borrador",
            description = "El texto como lo leería el empleado, rellenado con los datos de la empresa. No guarda nada.")
    @APIResponse(responseCode = "200", description = "El texto rellenado",
            content = @Content(schema = @Schema(implementation = Preview.class)))
    @APIResponse(responseCode = "400", description = "El borrador no se podría publicar (AVISO_NO_VALIDO)",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public Preview preview(PublishNotice borrador) {
        PublishNotice b = borrador == null ? new PublishNotice(null, null, null, null) : borrador;
        return new Preview(avisos.vistaPrevia(sesion.actual().companyId(), b));
    }

    @Schema(name = "VistaPreviaAviso")
    public record Preview(String text) {
    }

    @GET
    @Path("/employees/{id}")
    @RequiresPermission(Permission.EMPLOYEE_READ)
    @Operation(summary = "Qué versión aceptó un empleado",
            description = "`acceptedVersion` es null si nunca aceptó; `upToDate` es false si la vigente es otra "
                    + "(no puede marcar hasta aceptarla).")
    @APIResponse(responseCode = "200", description = "Su aceptación",
            content = @Content(schema = @Schema(implementation = AckStatus.class)))
    @APIResponse(responseCode = "404", description = "Empleado no encontrado en la empresa",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public AckStatus employee(@PathParam("id") Long id) {
        return avisos.estadoDe(sesion.actual().companyId(), id);
    }
}
