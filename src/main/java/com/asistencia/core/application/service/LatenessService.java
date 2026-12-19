package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.application.port.in.LatenessUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.application.port.out.HolidayRepository;
import com.asistencia.core.application.port.out.LeaveRequestRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.WorkScheduleRepository;
import com.asistencia.core.domain.model.DayStatus;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.Holiday;
import com.asistencia.core.domain.model.LeaveRequest;
import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.service.AttendanceSummarizer;
import com.asistencia.core.domain.service.AttendanceSummarizer.DayResult;
import com.asistencia.core.domain.service.AttendanceSummarizer.Person;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class LatenessService implements LatenessUseCase {

    private static final EmploymentHistory SIN_PERIODOS = new EmploymentHistory(List.of());

    private final PunchRepository marcaciones;
    private final EmployeeRepository empleados;
    private final WorkScheduleRepository horarios;
    private final EmploymentPeriodRepository periodos;
    private final HolidayRepository feriados;
    private final LeaveRequestRepository permisos;
    private final AttendanceRules reglas;
    private final Clock reloj;
    private final AttendanceSummarizer resumen;

    public LatenessService(PunchRepository marcaciones, EmployeeRepository empleados, WorkScheduleRepository horarios,
                           EmploymentPeriodRepository periodos, HolidayRepository feriados,
                           LeaveRequestRepository permisos, AttendanceRules reglas, Clock reloj) {
        this.marcaciones = marcaciones;
        this.empleados = empleados;
        this.horarios = horarios;
        this.periodos = periodos;
        this.feriados = feriados;
        this.permisos = permisos;
        this.reglas = reglas;
        this.reloj = reloj;
        this.resumen = new AttendanceSummarizer(reglas.pausaMaximaJornada(), reglas.zonaHoraria());
    }

    @Override
    public LatenessReport delDia(Long companyId, LocalDate fecha) {
        WorkSchedule horario = horarios.vigenteEl(companyId, fecha).orElse(null);
        WorkHours horasDelDia = horario == null ? null : horario.dias().get(fecha.getDayOfWeek());
        Optional<Holiday> feriado = feriados.entre(companyId, fecha, fecha).stream().findFirst();
        Map<Long, List<LeaveRequest>> permisosDe = permisos.aprobadosEntre(companyId, fecha, fecha).stream()
                .collect(Collectors.groupingBy(LeaveRequest::employeeId));
        Map<Long, EmploymentHistory> historias = periodos.historiasDeEmpresa(companyId);
        Instant ahora = reloj.instant();

        // Las marcas de cada uno ese día (los registros vienen en orden)
        List<DailyRecord> registros = marcaciones.registrosEntre(companyId, reglas.inicioDe(fecha), reglas.finDe(fecha));
        Map<Long, List<PunchTime>> marcasDe = registros.stream()
                .collect(Collectors.groupingBy(DailyRecord::empleadoId,
                        Collectors.mapping(r -> new PunchTime(r.tipo(), r.fechaHora()), Collectors.toList())));
        Set<LocalDate> diasFeriados = feriado.isPresent() ? Set.of(fecha) : Set.of();

        // El día de cada persona con el MISMO cálculo que las novedades de nómina y la app del empleado:
        // clasificarDias() con un solo día. De aquí salen el atraso, los que no han marcado y los justificados.
        Map<Long, Employee> porId = empleados.deEmpresa(companyId).stream()
                .collect(Collectors.toMap(Employee::id, e -> e));
        Map<Long, DayResult> clasificados = new HashMap<>();
        for (Employee e : porId.values()) {
            clasificados.put(e.id(), resumen.clasificarDias(persona(e, historias, permisosDe), List.of(fecha),
                    d -> horario, diasFeriados, marcasDe.getOrDefault(e.id(), List.of()), ahora).get(0));
        }

        // Una fila por quien marcó ENTRADA, en el orden en que llegaron
        List<EmployeeLateness> filas = new ArrayList<>();
        registros.stream()
                .filter(r -> r.tipo() == PunchType.ENTRADA)
                .map(DailyRecord::empleadoId)
                .distinct()
                .forEach(id -> {
                    Employee e = porId.get(id);
                    DayResult d = clasificados.get(id);
                    filas.add(new EmployeeLateness(id, d == null ? null : d.minutosTarde(),
                            e != null && !e.controlHorario()));
                });

        List<MissingEmployee> sinMarcar = new ArrayList<>();
        List<JustifiedEmployee> justificados = new ArrayList<>();
        porId.values().stream()
                .sorted(Comparator.comparing(Employee::nombre))
                .forEach(e -> {
                    DayStatus estado = clasificados.get(e.id()).estado();
                    if (estado == DayStatus.JUSTIFICADO) {
                        justificados.add(new JustifiedEmployee(e.id(), e.codigo(), e.nombre(),
                                permisosDe.get(e.id()).stream().filter(p -> p.justifica(fecha)).findFirst()
                                        .map(LeaveRequest::tipo).orElse(null)));
                    } else if (estado == DayStatus.AUSENTE
                            || (estado == DayStatus.PENDIENTE && resumen.yaDebiaEntrar(fecha, horario, ahora))) {
                        sinMarcar.add(new MissingEmployee(e.id(), e.codigo(), e.nombre(), estado == DayStatus.AUSENTE));
                    }
                });

        return new LatenessReport(horario != null, horasDelDia != null, feriado.map(Holiday::nombre).orElse(null),
                horasDelDia == null ? null : horasDelDia.entrada(), horario == null ? null : horario.toleranciaMin(),
                filas, sinMarcar, justificados);
    }

    private static Person persona(Employee e, Map<Long, EmploymentHistory> historias,
                                  Map<Long, List<LeaveRequest>> permisosDe) {
        return new Person(e.id(), e.controlHorario(), historias.getOrDefault(e.id(), SIN_PERIODOS),
                permisosDe.getOrDefault(e.id(), List.of()));
    }
}
