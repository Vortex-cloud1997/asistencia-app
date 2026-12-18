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
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.service.AttendanceSummarizer;
import com.asistencia.core.domain.service.AttendanceSummarizer.Person;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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

        // Quién marcó algo ese día y la primera ENTRADA de cada uno (los registros vienen en orden)
        List<DailyRecord> registros = marcaciones.registrosEntre(companyId, reglas.inicioDe(fecha), reglas.finDe(fecha));
        Set<Long> marcaron = registros.stream().map(DailyRecord::empleadoId).collect(Collectors.toSet());
        Map<Long, Instant> primeraEntrada = new LinkedHashMap<>();
        registros.stream()
                .filter(r -> r.tipo() == PunchType.ENTRADA)
                .forEach(r -> primeraEntrada.putIfAbsent(r.empleadoId(), r.fechaHora()));

        Map<Long, Employee> porId = empleados.deEmpresa(companyId).stream()
                .collect(Collectors.toMap(Employee::id, e -> e));
        List<EmployeeLateness> filas = new ArrayList<>();
        primeraEntrada.forEach((id, entrada) -> {
            Employee e = porId.get(id);
            boolean exento = e != null && !e.controlHorario();
            DayStatus estado = e == null ? DayStatus.NO_APLICA
                    : resumen.estadoDelDia(persona(e, historias, permisosDe), fecha, horario, feriado.isPresent(), true,
                    ahora);
            // El atraso solo existe si ese día cuenta como asistencia (no en feriados, permisos ni días de descanso)
            Integer atraso = estado == DayStatus.ASISTIO
                    ? horario.minutosDeAtraso(LocalDateTime.ofInstant(entrada, reglas.zonaHoraria())) : null;
            filas.add(new EmployeeLateness(id, atraso, exento));
        });

        List<MissingEmployee> sinMarcar = new ArrayList<>();
        List<JustifiedEmployee> justificados = new ArrayList<>();
        porId.values().stream()
                .sorted(Comparator.comparing(Employee::nombre))
                .forEach(e -> {
                    DayStatus estado = resumen.estadoDelDia(persona(e, historias, permisosDe), fecha, horario,
                            feriado.isPresent(), marcaron.contains(e.id()), ahora);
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
