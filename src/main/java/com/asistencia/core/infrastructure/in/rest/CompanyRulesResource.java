package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.AdminAccessUseCase.CurrentAdministrator;
import com.asistencia.core.application.port.in.CompanyRulesUseCase.ChangeRules;
import com.asistencia.core.application.port.in.CompanyRulesUseCase.RulesView;
import com.asistencia.core.application.port.in.CompanyRulesUseCase;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/**
 * Reglas de marcación de la empresa de la sesión: intervalo mínimo, jornada máxima, fuera de zona y red de la tablet.
 * Solo la ADMIN; cada cambio queda en la bitácora ({@code /api/admin/audit}).
 */
@Path("/api/admin/company/rules")
@AdminOnly
@SecurityRequirement(name = AdminResource.SCHEME)
@Tag(name = "Panel · Reglas de la empresa", description = "Reglas de marcación por empresa, con auditoría")
@APIResponse(responseCode = "401", description = "Sin sesión del panel, o sesión vencida o revocada",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@APIResponse(responseCode = "403", description = "Su rol no lo permite",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class CompanyRulesResource {

    private final CompanyRulesUseCase reglas;
    private final CurrentAdministratorHolder sesion;

    public CompanyRulesResource(CompanyRulesUseCase reglas, CurrentAdministratorHolder sesion) {
        this.reglas = reglas;
        this.sesion = sesion;
    }

    @GET
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Reglas actuales",
            description = "`byDefault` es true mientras la empresa use las del despliegue (nunca las guardó). "
                    + "Devuelve la `version` que hay que enviar al guardar.")
    @APIResponse(responseCode = "200", description = "Reglas de la empresa",
            content = @Content(schema = @Schema(implementation = RulesView.class)))
    public RulesView get() {
        return reglas.actuales(sesion.actual().companyId());
    }

    @PUT
    @RequiresPermission(Permission.COMPANY_SETTINGS)
    @Operation(summary = "Cambiar las reglas",
            description = "Se envían todas, con la `version` que se leyó. Sin cambios no se guarda nada. "
                    + "Cada cambio queda en la bitácora con el valor de antes y el de después.")
    @APIResponse(responseCode = "200", description = "Reglas guardadas",
            content = @Content(schema = @Schema(implementation = RulesView.class)))
    @APIResponse(responseCode = "400", description = "Fuera de rango: intervalo de 10 a 1800 s, jornada de 2 a 24 h",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "409", description = "Otra administradora las cambió desde que se leyeron",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public RulesView put(ChangeRules cambio, @Context HttpServerRequest request) {
        CurrentAdministrator yo = sesion.actual();
        ChangeRules c = cambio == null ? new ChangeRules(null, null, null, null, null) : cambio;
        RulesView guardadas = reglas.cambiar(yo.companyId(), c, Actor.administradora(yo.id(), yo.nombre()),
                ClientIp.de(request));
        Log.infof("Panel: administradora %d guardó las reglas de la empresa (versión %d)", yo.id(), guardadas.version());
        return guardadas;
    }
}
