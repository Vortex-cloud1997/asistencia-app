package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.DayStatus;
import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.LeaveRequest;
import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.model.Workday;
import com.asistencia.core.domain.service.DayClassifier.DayFacts;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Las novedades de un empleado en un período: cómo estuvo cada día (según {@link DayClassifier}), atrasos, jornadas
 * sin salida y tiempo trabajado. Solo interpreta los hechos; nada se guarda.
 *
 * <p>Las cuentas suman siempre: días laborables = asistió + justificados + ausencias + pendiente. Lo que marcó en un
 * día de descanso (fin de semana o feriado) va aparte: sirve para las horas extras, no es asistencia.
 */
public final class AttendanceSummarizer {

    private final WorkdayAssembler jornadas;
    private final DayClassifier clasificador;
    private final ZoneId zonaHoraria;

    public AttendanceSummarizer(Duration pausaMaxima, ZoneId zonaHoraria) {
        this.jornadas = new WorkdayAssembler(pausaMaxima, zonaHoraria);
        this.clasificador = new DayClassifier(zonaHoraria);
        this.zonaHoraria = zonaHoraria;
    }

    /**
     * Lo que hace falta saber de un empleado.
     *
     * @param controlHorario false = cargo de confianza: no tiene atrasos ni ausencias
     * @param historia       sus períodos laborales (fuera de ellos, nada cuenta)
     * @param permisos       sus permisos APROBADOS que tocan el período
     */
    public record Person(Long id, boolean controlHorario, EmploymentHistory historia, List<LeaveRequest> permisos) {
    }

    /**
     * Las novedades de un empleado en el período. Los conteos de días son null sin control de horario.
     *
     * @param workingDays        días laborables: asistió + justificados + ausencias + pendiente
     * @param attendedDays       días laborables con al menos una marcación
     * @param justifiedDays      días laborables cubiertos por un permiso aprobado
     * @param absentDays         días laborables sin ninguna marcación ni permiso (ausencias)
     * @param pendingDays        hoy, todavía sin marcar y antes de su hora de salida (0 o 1)
     * @param restDaysWorked     días de descanso (no laborables o feriados) en que marcó: aparte, para horas extras
     * @param lateCount          días con atraso
     * @param lateMinutes        minutos de atraso sumados
     * @param incompleteWorkdays jornadas sin SALIDA (sin contar la de hoy, que puede estar en curso)
     * @param workedMinutes      minutos de las jornadas, sin contar tramos sin SALIDA (nunca se inventa la salida)
     */
    public record Summary(Long employeeId, Integer workingDays, Integer attendedDays, Integer justifiedDays,
                          Integer absentDays, Integer pendingDays, int restDaysWorked, int lateCount, int lateMinutes,
                          int incompleteWorkdays, long workedMinutes) {
    }

    /**
     * Un día ya clasificado: lo mismo que ve RR. HH. en las novedades y el empleado en su app.
     *
     * @param minutosTarde solo en un día ASISTIO con horario: los minutos de atraso de su primera ENTRADA (0 = a
     *                     tiempo); null en cualquier otro estado
     */
    public record DayResult(LocalDate dia, DayStatus estado, Integer minutosTarde, boolean marco) {
    }

    /**
     * Cómo estuvo ese día, con los hechos ya buscados.
     *
     * @param marco    tiene alguna marcación ese día
     * @param feriado  es feriado de la empresa
     */
    public DayStatus estadoDelDia(Person persona, LocalDate dia, WorkSchedule horario, boolean feriado, boolean marco,
                                  Instant ahora) {
        boolean justificado = persona.permisos().stream().anyMatch(p -> p.justifica(dia));
        return clasificador.clasificar(new DayFacts(dia, persona.historia().trabajaba(dia), persona.controlHorario(),
                horario, feriado, justificado, marco), ahora);
    }

    /** ¿Ya pasaron su hora de entrada y la gracia? */
    public boolean yaDebiaEntrar(LocalDate dia, WorkSchedule horario, Instant ahora) {
        return clasificador.yaDebiaEntrar(dia, horario, ahora);
    }

    /** ¿Ya pasó su hora de salida? */
    public boolean yaDebiaSalir(LocalDate dia, WorkSchedule horario, Instant ahora) {
        return clasificador.yaDebiaSalir(dia, horario, ahora);
    }

    /**
     * Cada día del período, clasificado y con su atraso. Es la única fuente: {@link #resumir} cuenta sobre esto.
     *
     * @param dias      los días del período, en orden
     * @param horarioDe el horario que regía cada día (null = la empresa no tenía horario)
     * @param feriados  los feriados de la empresa en el período
     * @param marcas    las marcas válidas del empleado en el período
     * @param ahora     el momento de la consulta
     */
    public List<DayResult> clasificarDias(Person persona, List<LocalDate> dias,
                                          Function<LocalDate, WorkSchedule> horarioDe, Set<LocalDate> feriados,
                                          List<PunchTime> marcas, Instant ahora) {
        Set<LocalDate> conMarcas = marcas.stream()
                .map(m -> LocalDate.ofInstant(m.momento(), zonaHoraria))
                .collect(Collectors.toSet());
        Map<LocalDate, LocalDateTime> primeraEntrada = primerasEntradas(marcas, new HashSet<>(dias));
        return dias.stream().map(dia -> {
            WorkSchedule horario = horarioDe.apply(dia);
            boolean marco = conMarcas.contains(dia);
            DayStatus estado = estadoDelDia(persona, dia, horario, feriados.contains(dia), marco, ahora);
            // El atraso solo existe en un día laborable en que asistió (no en feriados ni con permiso)
            LocalDateTime entrada = primeraEntrada.get(dia);
            Integer tarde = estado == DayStatus.ASISTIO && entrada != null ? horario.minutosDeAtraso(entrada) : null;
            return new DayResult(dia, estado, tarde, marco);
        }).toList();
    }

    /**
     * @param dias      los días del período, en orden
     * @param horarioDe el horario que regía cada día (null = la empresa no tenía horario)
     * @param feriados  los feriados de la empresa en el período
     * @param marcas    las marcas del empleado en el período (pueden incluir la madrugada siguiente)
     * @param ahora     el momento de la consulta
     */
    public Summary resumir(Person persona, List<LocalDate> dias, Function<LocalDate, WorkSchedule> horarioDe,
                           Set<LocalDate> feriados, List<PunchTime> marcas, Instant ahora) {
        Set<LocalDate> periodo = new HashSet<>(dias);
        LocalDate hoy = LocalDate.ofInstant(ahora, zonaHoraria);

        Map<DayStatus, Integer> cuenta = new EnumMap<>(DayStatus.class);
        int descansoTrabajado = 0;
        int atrasos = 0;
        int minutosTarde = 0;
        for (DayResult d : clasificarDias(persona, dias, horarioDe, feriados, marcas, ahora)) {
            cuenta.merge(d.estado(), 1, Integer::sum);
            if (d.marco() && (d.estado() == DayStatus.NO_LABORABLE || d.estado() == DayStatus.FERIADO)) {
                descansoTrabajado++;
            }
            if (d.minutosTarde() != null && d.minutosTarde() > 0) {
                atrasos++;
                minutosTarde += d.minutosTarde();
            }
        }

        List<Workday> delPeriodo = jornadas.armar(marcas).stream()
                .filter(j -> periodo.contains(j.fecha()))
                .toList();
        int incompletas = (int) delPeriodo.stream()
                .filter(j -> !j.estaCompleta() && !j.fecha().equals(hoy))
                .count();
        long minutos = delPeriodo.stream().mapToLong(j -> j.trabajado().toMinutes()).sum();

        if (!persona.controlHorario()) {
            return new Summary(persona.id(), null, null, null, null, null, descansoTrabajado, 0, 0, incompletas,
                    minutos);
        }
        int asistio = cuenta.getOrDefault(DayStatus.ASISTIO, 0);
        int justificados = cuenta.getOrDefault(DayStatus.JUSTIFICADO, 0);
        int ausencias = cuenta.getOrDefault(DayStatus.AUSENTE, 0);
        int pendientes = cuenta.getOrDefault(DayStatus.PENDIENTE, 0);
        return new Summary(persona.id(), asistio + justificados + ausencias + pendientes, asistio, justificados,
                ausencias, pendientes, descansoTrabajado, atrasos, minutosTarde, incompletas, minutos);
    }

    /** La primera ENTRADA de cada día del período (en la hora local de la empresa). */
    private Map<LocalDate, LocalDateTime> primerasEntradas(List<PunchTime> marcas, Set<LocalDate> periodo) {
        Map<LocalDate, LocalDateTime> primeras = new LinkedHashMap<>();
        marcas.stream()
                .filter(m -> m.tipo() == PunchType.ENTRADA)
                .sorted(Comparator.comparing(PunchTime::momento))
                .map(m -> LocalDateTime.ofInstant(m.momento(), zonaHoraria))
                .filter(local -> periodo.contains(local.toLocalDate()))
                .forEach(local -> primeras.putIfAbsent(local.toLocalDate(), local));
        return primeras;
    }
}
