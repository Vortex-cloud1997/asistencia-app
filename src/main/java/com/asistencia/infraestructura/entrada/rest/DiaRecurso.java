package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Pantalla "Hoy" del supervisor.
 * PENDIENTE: en el prototipo no pide login. Antes de producción, proteger (rol supervisor).
 */
@Path("/api/hoy")
public class DiaRecurso {

    private final ConsultarDiaCasoDeUso consultarDia;
    private final ReglasAsistencia reglas;
    private final Clock reloj;

    public DiaRecurso(ConsultarDiaCasoDeUso consultarDia, ReglasAsistencia reglas, Clock reloj) {
        this.consultarDia = consultarDia;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    /** /api/hoy o /api/hoy?fecha=2026-12-03 */
    @GET
    public List<RegistroDelDia> consultar(@QueryParam("fecha") LocalDate fecha) {
        return consultarDia.consultar(fecha != null ? fecha : reglas.diaDe(reloj.instant()));
    }
}
