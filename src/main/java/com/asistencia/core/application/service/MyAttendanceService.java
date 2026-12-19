package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.MyAttendanceUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.application.port.out.HolidayRepository;
import com.asistencia.core.application.port.out.LeaveRequestRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.PunchRepository.RawFilter;
import com.asistencia.core.application.port.out.PunchRepository.RawPunch;
import com.asistencia.core.application.port.out.WorkScheduleRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.DayStatus;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.Holiday;
import com.asistencia.core.domain.model.LeaveRequest;
import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.service.AttendanceSummarizer;
import com.asistencia.core.domain.service.AttendanceSummarizer.DayResult;
import com.asistencia.core.domain.service.AttendanceSummarizer.Person;
import com.asistencia.core.domain.service.AttendanceSummarizer.Summary;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * La asistencia del empleado, armada con el mismo {@link AttendanceSummarizer} que las novedades de nómina: los
 * estados, los atrasos y los totales salen de la misma función. Nada se calcula dos veces.
 */
@ApplicationScoped
public class MyAttendanceService implements MyAttendanceUseCase {

    private final EmployeeRepository empleados;
    private final PunchRepository marcaciones;
    private final WorkScheduleRepository horarios;
    private final HolidayRepository feriados;
    private final LeaveRequestRepository permisos;
    private final EmploymentPeriodRepository periodos;
    private final AttendanceRules reglas;
    private final Clock reloj;
    private final AttendanceSummarizer resumen;

    public MyAttendanceService(EmployeeRepository empleados, PunchRepository marcaciones,
                               WorkScheduleRepository horarios, HolidayRepository feriados,
                               LeaveRequestRepository permisos, EmploymentPeriodRepository periodos,
                               AttendanceRules reglas, Clock reloj) {
        this.empleados = empleados;
        this.marcaciones = marcaciones;
        this.horarios = horarios;
        this.feriados = feriados;
        this.permisos = permisos;
        this.periodos = periodos;
        this.reglas = reglas;
        this.reloj = reloj;
        this.resumen = new AttendanceSummarizer(reglas.pausaMaximaJornada(), reglas.zonaHoraria());
    }

    @Override
    public MyMonth delMes(Long companyId, Long employeeId, YearMonth mes) {
        Instant ahora = reloj.instant();
        YearMonth actual = YearMonth.from(reglas.diaDe(ahora));
        if (mes == null || mes.isAfter(actual) || mes.isBefore(actual.minusMonths(MESES_ATRAS))) {
            throw new DomainException(CoreError.MES_NO_DISPONIBLE);
        }
        Hechos h = hechos(empleado(companyId, employeeId), mes.atDay(1), mes.atEndOfMonth(), ahora);
        // Los mismos totales que su fila en las novedades de nómina: la misma función, con los mismos datos
        Summary s = resumen.resumir(h.persona(), h.fechas(), h.horarioDelDia()::get, h.feriados().keySet(),
                h.validas(), ahora);
        MyTotals totales = new MyTotals(s.workingDays(), s.attendedDays(), s.justifiedDays(), s.absentDays(),
                s.lateCount(), s.lateMinutes(), s.incompleteWorkdays());
        return new MyMonth(mes, h.persona().controlHorario(), totales, h.dias());
    }

    @Override
    public MyToday deHoy(Long companyId, Long employeeId) {
        Instant ahora = reloj.instant();
        LocalDate hoy = reglas.diaDe(ahora);
        LocalDate ayer = hoy.minusDays(1);
        Hechos h = hechos(empleado(companyId, employeeId), ayer, hoy, ahora);
        MyDay deHoy = h.dias().get(1);

        List<Notice> avisos = new ArrayList<>();
        WorkSchedule horario = h.horarioDelDia().get(hoy);
        if (deHoy.status() == DayStatus.AUSENTE
                || deHoy.status() == DayStatus.PENDIENTE && resumen.yaDebiaEntrar(hoy, horario, ahora)) {
            avisos.add(Notice.FALTA_ENTRADA);
        }
        PunchType ultima = deHoy.punches().stream().filter(m -> !m.annulled()).reduce((a, b) -> b)
                .map(MyPunch::type).orElse(null);
        if (deHoy.status() == DayStatus.ASISTIO && ultima == PunchType.ENTRADA
                && resumen.yaDebiaSalir(hoy, horario, ahora)) {
            avisos.add(Notice.FALTA_SALIDA);
        }
        // La misma regla que «Sin salida» de las novedades, solo para ayer
        if (resumen.resumir(h.persona(), List.of(ayer), h.horarioDelDia()::get, h.feriados().keySet(), h.validas(),
                ahora).incompleteWorkdays() > 0) {
            avisos.add(Notice.AYER_SIN_SALIDA);
        }
        return new MyToday(deHoy, avisos);
    }

    private Employee empleado(Long companyId, Long employeeId) {
        return empleados.porId(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
    }

    /** Todo lo que hace falta del empleado en esos días, con las mismas fuentes que las novedades de nómina. */
    private Hechos hechos(Employee e, LocalDate desde, LocalDate hasta, Instant ahora) {
        Long companyId = e.companyId();
        List<LocalDate> dias = desde.datesUntil(hasta.plusDays(1)).toList();
        Map<LocalDate, WorkSchedule> horarioDelDia = new HashMap<>();
        for (LocalDate dia : dias) {
            horarios.vigenteEl(companyId, dia).ifPresent(horario -> horarioDelDia.put(dia, horario));
        }
        Map<LocalDate, String> feriadosDelPeriodo = feriados.entre(companyId, desde, hasta).stream()
                .collect(Collectors.toMap(Holiday::fecha, Holiday::nombre, (a, b) -> a));
        List<LeaveRequest> susPermisos = permisos.aprobadosEntre(companyId, desde, hasta).stream()
                .filter(p -> p.employeeId().equals(e.id()))
                .toList();
        Person persona = new Person(e.id(), e.controlHorario(), periodos.historiaDe(e.id()), susPermisos);

        // Hasta la madrugada siguiente: una jornada que cruza la medianoche es del día de su ENTRADA
        List<RawPunch> todas = marcaciones.crudasEntre(companyId, reglas.inicioDe(desde),
                reglas.finDe(hasta.plusDays(1)), new RawFilter(e.id(), null, true));
        List<PunchTime> validas = todas.stream()
                .filter(m -> !m.anulada())
                .map(m -> new PunchTime(m.tipo(), m.fechaHora()))
                .toList();
        Map<LocalDate, List<MyPunch>> marcasDelDia = todas.stream()
                .collect(Collectors.groupingBy(m -> reglas.diaDe(m.fechaHora()),
                        Collectors.mapping(MyAttendanceService::vista, Collectors.toList())));

        List<MyDay> resultado = resumen.clasificarDias(persona, dias, horarioDelDia::get,
                        feriadosDelPeriodo.keySet(), validas, ahora).stream()
                .map(d -> dia(d, feriadosDelPeriodo, susPermisos, marcasDelDia))
                .toList();
        return new Hechos(persona, dias, horarioDelDia, feriadosDelPeriodo, validas, resultado);
    }

    private static MyDay dia(DayResult d, Map<LocalDate, String> feriados, List<LeaveRequest> permisos,
                             Map<LocalDate, List<MyPunch>> marcas) {
        LeaveRequest.LeaveType permiso = permisos.stream().filter(p -> p.justifica(d.dia())).findFirst()
                .map(LeaveRequest::tipo).orElse(null);
        // Fuera de su empleo no se muestra nada de ese día
        boolean aplica = d.estado() != DayStatus.NO_APLICA;
        return new MyDay(d.dia(), d.estado(), d.minutosTarde(), aplica ? feriados.get(d.dia()) : null,
                aplica ? permiso : null, aplica ? marcas.getOrDefault(d.dia(), List.of()) : List.of());
    }

    private static MyPunch vista(RawPunch m) {
        return new MyPunch(m.tipo(), m.fechaHora(), m.origen(), m.sede(), m.otraSede(), m.teletrabajo(),
                m.conFoto(), m.anulada(), m.motivo());
    }

    /** Lo buscado una sola vez; los días y los totales salen de aquí. */
    private record Hechos(Person persona, List<LocalDate> fechas, Map<LocalDate, WorkSchedule> horarioDelDia,
                          Map<LocalDate, String> feriados, List<PunchTime> validas, List<MyDay> dias) {
    }
}
