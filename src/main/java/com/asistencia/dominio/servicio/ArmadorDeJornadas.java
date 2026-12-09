package com.asistencia.dominio.servicio;

import com.asistencia.dominio.modelo.Jornada;
import com.asistencia.dominio.modelo.Marca;
import com.asistencia.dominio.modelo.TipoMarcacion;
import com.asistencia.dominio.modelo.Tramo;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Agrupa las marcas de UN empleado en jornadas: cada ENTRADA con su SALIDA forma un tramo, y los tramos
 * separados por una pausa corta forman una jornada. Solo interpreta; las marcas guardadas no cambian.
 */
public final class ArmadorDeJornadas {

    private final Duration pausaMaxima;
    private final ZoneId zonaHoraria;

    public ArmadorDeJornadas(Duration pausaMaxima, ZoneId zonaHoraria) {
        this.pausaMaxima = pausaMaxima;
        this.zonaHoraria = zonaHoraria;
    }

    public List<Jornada> armar(List<Marca> marcas) {
        List<Marca> enOrden = marcas.stream().sorted(Comparator.comparing(Marca::momento)).toList();
        Armado armado = new Armado();
        for (Marca marca : enOrden) {
            if (marca.tipo() == TipoMarcacion.ENTRADA) {
                armado.entrada(marca.momento());
            } else {
                armado.salida(marca.momento());
            }
        }
        return armado.terminar();
    }

    /** Estado del recorrido; vive solo durante una llamada a {@link #armar}. */
    private final class Armado {

        private final List<Jornada> jornadas = new ArrayList<>();
        private final List<Tramo> tramos = new ArrayList<>();
        private Instant entradaAbierta;
        private Instant ultimaSalida;

        void entrada(Instant momento) {
            if (entradaAbierta != null) {
                // ENTRADA tras ENTRADA: la anterior quedó sin salida y su jornada termina ahí
                tramos.add(Tramo.abierto(entradaAbierta));
                cerrarJornada();
            } else if (ultimaSalida != null && Duration.between(ultimaSalida, momento).compareTo(pausaMaxima) > 0) {
                cerrarJornada();
            }
            entradaAbierta = momento;
        }

        void salida(Instant momento) {
            if (entradaAbierta == null) {
                // Su ENTRADA quedó antes del rango consultado: pertenece a una jornada anterior
                return;
            }
            tramos.add(new Tramo(entradaAbierta, momento));
            entradaAbierta = null;
            ultimaSalida = momento;
        }

        List<Jornada> terminar() {
            if (entradaAbierta != null) {
                tramos.add(Tramo.abierto(entradaAbierta));
            }
            cerrarJornada();
            return List.copyOf(jornadas);
        }

        private void cerrarJornada() {
            if (!tramos.isEmpty()) {
                LocalDate fecha = LocalDate.ofInstant(tramos.getFirst().entrada(), zonaHoraria);
                jornadas.add(new Jornada(fecha, tramos));
                tramos.clear();
            }
            entradaAbierta = null;
            ultimaSalida = null;
        }
    }
}
