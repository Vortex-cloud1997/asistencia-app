package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Pantalla "Hoy" del supervisor.
 * PENDIENTE: en el prototipo no pide login. Antes de producción, proteger (rol supervisor).
 */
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
            description = "Lista las marcaciones del día en la zona horaria de la empresa, en orden. "
                    + "⚠️ En el prototipo no pide autenticación.")
    public List<RegistroDelDia> consultar(
            @Parameter(description = "Día a consultar (por defecto, hoy)", example = "2026-12-03")
            @QueryParam("fecha") LocalDate fecha) {
        return consultarDia.consultar(fecha != null ? fecha : reglas.diaDe(reloj.instant()));
    }
}
