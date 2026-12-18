package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.port.in.HolidayTemplateUseCase.TemplateEntry;
import com.asistencia.core.application.port.in.HolidayTemplateUseCase;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.shared.infrastructure.rest.ApiError;
import com.asistencia.shared.infrastructure.rest.ClientIp;
import io.quarkus.logging.Log;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

/**
 * Operador: la lista base de feriados nacionales por año. Cada empresa la copia desde su panel y la ajusta. Se carga
 * a mano (con el calendario oficial): la app nunca consulta servicios externos.
 */
@Path("/api/operator/holiday-templates")
@OperatorOnly
@Tag(name = "Operador", description = "Alta de empresas y tablets. Requiere la llave del operador.")
@SecurityRequirement(name = OperatorResource.SCHEME)
@APIResponse(responseCode = "401", description = "Llave de operador no válida",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
public class HolidayTemplateResource {

    private final HolidayTemplateUseCase plantillas;

    public HolidayTemplateResource(HolidayTemplateUseCase plantillas) {
        this.plantillas = plantillas;
    }

    @GET
    @Path("/{year}")
    @Operation(summary = "Feriados nacionales de un año", description = "Vacía si todavía no se cargó.")
    public List<TemplateEntry> get(@PathParam("year") int year) {
        return plantillas.ver(year);
    }

    @PUT
    @Path("/{year}")
    @Operation(summary = "Reemplazar los feriados nacionales de un año",
            description = "Se envía la lista completa del año (con los traslados ya aplicados). Las empresas que ya la "
                    + "copiaron no cambian solas: su ADMIN vuelve a cargarla o corrige la fecha.")
    @APIResponse(responseCode = "200", description = "Lista guardada, por fecha")
    @APIResponse(responseCode = "400", description = "Vacía, con fechas de otro año, repetidas o sin nombre",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Audited
    public List<TemplateEntry> replace(@PathParam("year") int year, List<TemplateEntry> entries,
                                       @Context HttpServerRequest http) {
        List<TemplateEntry> guardada = plantillas.reemplazar(year, entries, Actor.operador(), ClientIp.de(http));
        Log.infof("Operador: plantilla de feriados %d reemplazada (%d fechas)", year, guardada.size());
        return guardada;
    }
}
