package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.MarcacionRepositorio;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;

@ApplicationScoped
public class ConsultarDiaServicio implements ConsultarDiaCasoDeUso {

    private final MarcacionRepositorio marcaciones;
    private final ReglasAsistencia reglas;

    public ConsultarDiaServicio(MarcacionRepositorio marcaciones, ReglasAsistencia reglas) {
        this.marcaciones = marcaciones;
        this.reglas = reglas;
    }

    @Override
    public List<RegistroDelDia> consultar(LocalDate fecha) {
        return marcaciones.registrosEntre(reglas.inicioDe(fecha), reglas.finDe(fecha));
    }
}
