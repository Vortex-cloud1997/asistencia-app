package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkPeriod;
import com.asistencia.core.domain.model.Workday;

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
public final class WorkdayAssembler {

    private final Duration pausaMaxima;
    private final ZoneId zonaHoraria;

    public WorkdayAssembler(Duration pausaMaxima, ZoneId zonaHoraria) {
        this.pausaMaxima = pausaMaxima;
        this.zonaHoraria = zonaHoraria;
    }

    public List<Workday> armar(List<PunchTime> marcas) {
        List<PunchTime> enOrden = marcas.stream().sorted(Comparator.comparing(PunchTime::momento)).toList();
        Assembly armado = new Assembly();
        for (PunchTime marca : enOrden) {
            if (marca.tipo() == PunchType.ENTRADA) {
                armado.entrada(marca.momento());
            } else {
                armado.salida(marca.momento());
            }
        }
        return armado.terminar();
    }

    /** Estado del recorrido; vive solo durante una llamada a {@link #armar}. */
    private final class Assembly {

        private final List<Workday> jornadas = new ArrayList<>();
        private final List<WorkPeriod> tramos = new ArrayList<>();
        private Instant entradaAbierta;
        private Instant ultimaSalida;

        void entrada(Instant momento) {
            if (entradaAbierta != null) {
                // ENTRADA tras ENTRADA: la anterior quedó sin salida y su jornada termina ahí
                tramos.add(WorkPeriod.abierto(entradaAbierta));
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
            tramos.add(new WorkPeriod(entradaAbierta, momento));
            entradaAbierta = null;
            ultimaSalida = momento;
        }

        List<Workday> terminar() {
            if (entradaAbierta != null) {
                tramos.add(WorkPeriod.abierto(entradaAbierta));
            }
            cerrarJornada();
            return List.copyOf(jornadas);
        }

        private void cerrarJornada() {
            if (!tramos.isEmpty()) {
                LocalDate fecha = LocalDate.ofInstant(tramos.getFirst().entrada(), zonaHoraria);
                jornadas.add(new Workday(fecha, tramos));
                tramos.clear();
            }
            entradaAbierta = null;
            ultimaSalida = null;
        }
    }
}
