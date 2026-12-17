package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
import com.asistencia.core.domain.model.Workday;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Lee la asistencia de un empleado en un período: qué días debía marcar, cuáles marcó, atrasos, jornadas sin
 * salida y tiempo trabajado. Solo interpreta las marcas; nada se guarda.
 *
 * <p>Sin fecha de ingreso en los datos, un empleado «debe marcar» desde el día de su primera marcación: así quien
 * entró a mitad de mes no aparece con faltas falsas. Quien nunca marcó no debe ningún día todavía.
 */
public final class AttendanceSummarizer {

    private final WorkdayAssembler jornadas;
    private final ZoneId zonaHoraria;

    public AttendanceSummarizer(Duration pausaMaxima, ZoneId zonaHoraria) {
        this.jornadas = new WorkdayAssembler(pausaMaxima, zonaHoraria);
        this.zonaHoraria = zonaHoraria;
    }

    /**
     * Lo que hace falta saber de un empleado.
     *
     * @param controlHorario false = cargo de confianza: no tiene atrasos ni días sin marcar
     * @param desde          el día de su primera marcación (null si nunca marcó)
     */
    public record Person(Long id, boolean controlHorario, LocalDate desde) {
    }

    /**
     * El resumen de un empleado en el período.
     *
     * @param workingDays        días en que debía marcar (null si no tiene control de horario)
     * @param daysWithEntry      días con al menos una ENTRADA
     * @param daysWithoutPunch   días en que debía marcar y no marcó ENTRADA (null sin control de horario)
     * @param lateCount          días con atraso
     * @param lateMinutes        minutos de atraso sumados
     * @param incompleteWorkdays jornadas sin SALIDA (sin contar la de hoy, que puede estar en curso)
     * @param workedMinutes      minutos de las jornadas, sin contar tramos sin SALIDA (nunca se inventa la salida)
     */
    public record Summary(Long employeeId, Integer workingDays, int daysWithEntry, Integer daysWithoutPunch,
                          int lateCount, int lateMinutes, int incompleteWorkdays, long workedMinutes) {
    }

    /**
     * ¿Ya debía haber marcado su ENTRADA ese día? Sí cuando: tiene control de horario, ya había empezado a marcar,
     * el horario de ese día lo incluye y ya pasaron la hora de entrada y la gracia.
     */
    public boolean debioMarcar(Person persona, LocalDate dia, WorkSchedule horario, Instant ahora) {
        if (!persona.controlHorario() || persona.desde() == null || dia.isBefore(persona.desde()) || horario == null) {
            return false;
        }
        WorkHours horas = horario.dias().get(dia.getDayOfWeek());
        if (horas == null) {
            return false;
        }
        Instant limite = dia.atTime(horas.entrada()).plusMinutes(horario.toleranciaMin()).atZone(zonaHoraria).toInstant();
        return !ahora.isBefore(limite);
    }

    /**
     * @param dias      los días del período, en orden
     * @param horarioDe el horario que regía cada día (null = la empresa no tenía horario)
     * @param marcas    las marcas del empleado en el período (pueden incluir la madrugada siguiente)
     * @param ahora     el momento de la consulta: hoy solo cuenta como «sin marcar» si ya pasó su entrada
     */
    public Summary resumir(Person persona, List<LocalDate> dias, Function<LocalDate, WorkSchedule> horarioDe,
                           List<PunchTime> marcas, Instant ahora) {
        Set<LocalDate> periodo = new HashSet<>(dias);
        LocalDate hoy = LocalDate.ofInstant(ahora, zonaHoraria);

        // La primera ENTRADA de cada día (en la hora local de la empresa)
        Map<LocalDate, LocalDateTime> primeraEntrada = new LinkedHashMap<>();
        marcas.stream()
                .filter(m -> m.tipo() == PunchType.ENTRADA)
                .sorted(Comparator.comparing(PunchTime::momento))
                .map(m -> LocalDateTime.ofInstant(m.momento(), zonaHoraria))
                .filter(local -> periodo.contains(local.toLocalDate()))
                .forEach(local -> primeraEntrada.putIfAbsent(local.toLocalDate(), local));

        Integer debia = null;
        Integer sinMarcar = null;
        int atrasos = 0;
        int minutosTarde = 0;
        if (persona.controlHorario()) {
            int dDebia = 0;
            int dSinMarcar = 0;
            for (LocalDate dia : dias) {
                WorkSchedule horario = horarioDe.apply(dia);
                if (debioMarcar(persona, dia, horario, ahora)) {
                    dDebia++;
                    if (!primeraEntrada.containsKey(dia)) {
                        dSinMarcar++;
                    }
                }
                LocalDateTime entrada = primeraEntrada.get(dia);
                Integer tarde = entrada == null || horario == null ? null : horario.minutosDeAtraso(entrada);
                if (tarde != null && tarde > 0) {
                    atrasos++;
                    minutosTarde += tarde;
                }
            }
            debia = dDebia;
            sinMarcar = dSinMarcar;
        }

        List<Workday> delPeriodo = jornadas.armar(marcas).stream()
                .filter(j -> periodo.contains(j.fecha()))
                .toList();
        int incompletas = (int) delPeriodo.stream()
                .filter(j -> !j.estaCompleta() && !j.fecha().equals(hoy))
                .count();
        long minutos = delPeriodo.stream().mapToLong(j -> j.trabajado().toMinutes()).sum();

        return new Summary(persona.id(), debia, primeraEntrada.size(), sinMarcar, atrasos, minutosTarde, incompletas,
                minutos);
    }
}
