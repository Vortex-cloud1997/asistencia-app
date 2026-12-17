package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.application.port.in.LatenessUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.WorkScheduleRepository;
import com.asistencia.core.domain.model.Employee;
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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class LatenessService implements LatenessUseCase {

    private final PunchRepository marcaciones;
    private final EmployeeRepository empleados;
    private final WorkScheduleRepository horarios;
    private final AttendanceRules reglas;
    private final Clock reloj;
    private final AttendanceSummarizer resumen;

    public LatenessService(PunchRepository marcaciones, EmployeeRepository empleados, WorkScheduleRepository horarios,
                           AttendanceRules reglas, Clock reloj) {
        this.marcaciones = marcaciones;
        this.empleados = empleados;
        this.horarios = horarios;
        this.reglas = reglas;
        this.reloj = reloj;
        this.resumen = new AttendanceSummarizer(reglas.pausaMaximaJornada(), reglas.zonaHoraria());
    }

    @Override
    public LatenessReport delDia(Long companyId, LocalDate fecha) {
        WorkSchedule horario = horarios.vigenteEl(companyId, fecha).orElse(null);
        WorkHours horasDelDia = horario == null ? null : horario.dias().get(fecha.getDayOfWeek());

        // La primera ENTRADA del día de cada empleado (los registros vienen en orden)
        Map<Long, Instant> primeraEntrada = new LinkedHashMap<>();
        List<DailyRecord> registros = marcaciones.registrosEntre(companyId, reglas.inicioDe(fecha), reglas.finDe(fecha));
        registros.stream()
                .filter(r -> r.tipo() == PunchType.ENTRADA)
                .forEach(r -> primeraEntrada.putIfAbsent(r.empleadoId(), r.fechaHora()));
        List<Employee> deLaEmpresa = empleados.deEmpresa(companyId);
        Set<Long> sinControl = deLaEmpresa.stream()
                .filter(e -> !e.controlHorario())
                .map(Employee::id)
                .collect(Collectors.toSet());

        List<EmployeeLateness> filas = primeraEntrada.entrySet().stream()
                .map(e -> {
                    boolean exento = sinControl.contains(e.getKey());
                    Integer atraso = horasDelDia == null || exento ? null
                            : horario.minutosDeAtraso(LocalDateTime.ofInstant(e.getValue(), reglas.zonaHoraria()));
                    return new EmployeeLateness(e.getKey(), atraso, exento);
                })
                .toList();
        return new LatenessReport(horario != null, horasDelDia != null,
                horasDelDia == null ? null : horasDelDia.entrada(),
                horario == null ? null : horario.toleranciaMin(), filas,
                sinMarcar(companyId, fecha, horario, deLaEmpresa, primeraEntrada.keySet()));
    }

    /** Quienes ya debían haber marcado ENTRADA ese día y no lo hicieron, por nombre. */
    private List<MissingEmployee> sinMarcar(Long companyId, LocalDate fecha, WorkSchedule horario,
                                            List<Employee> deLaEmpresa, Set<Long> marcaron) {
        if (horario == null) {
            return List.of();
        }
        Map<Long, Instant> primeras = marcaciones.primerasMarcaciones(companyId);
        Instant ahora = reloj.instant();
        return deLaEmpresa.stream()
                .filter(Employee::activo)
                .filter(e -> !marcaron.contains(e.id()))
                .filter(e -> {
                    Instant primera = primeras.get(e.id());
                    Person persona = new Person(e.id(), e.controlHorario(), primera == null ? null : reglas.diaDe(primera));
                    return resumen.debioMarcar(persona, fecha, horario, ahora);
                })
                .sorted(Comparator.comparing(Employee::nombre))
                .map(e -> new MissingEmployee(e.id(), e.codigo(), e.nombre()))
                .toList();
    }
}
