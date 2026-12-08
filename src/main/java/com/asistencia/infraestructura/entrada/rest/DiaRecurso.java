package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** TODO: proteger con rol de supervisor antes de producción. */
@Path("/api/hoy")
@Tag(name = "Supervisor", description = "Consulta de marcaciones")
public class DiaRecurso {

    private final ConsultarDiaCasoDeUso consultarDia;
    private final ReglasAsistencia reglas;
    private final Clock reloj;

    public DiaRecurso(ConsultarDiaCasoDeUso consultarDia, ReglasAsistencia reglas, Clock reloj) {
        this.consultarDia = consultarDia;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @GET
    @Operation(summary = "Marcaciones de un día",
            description = "Lista las marcaciones del día de una empresa, en su zona horaria y en orden. "
                    + "Sin autenticación: solo responde si hay una única empresa activa.")
    @APIResponse(responseCode = "403", description = "Hay más de una empresa activa: requiere autenticación de supervisor",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    @APIResponse(responseCode = "404", description = "Empresa no encontrada o inactiva",
            content = @Content(schema = @Schema(implementation = ErrorApi.class)))
    public List<RegistroDelDia> consultar(
            @Parameter(description = "Código público de la empresa", example = "demo", required = true)
            @QueryParam("empresa") String empresa,
            @Parameter(description = "Día a consultar (por defecto, hoy)", example = "2026-12-03")
            @QueryParam("fecha") LocalDate fecha) {
        return consultarDia.consultar(empresa, fecha != null ? fecha : reglas.diaDe(reloj.instant()));
    }
}
