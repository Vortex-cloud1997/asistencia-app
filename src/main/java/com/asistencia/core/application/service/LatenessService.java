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
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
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

    public LatenessService(PunchRepository marcaciones, EmployeeRepository empleados, WorkScheduleRepository horarios,
                           AttendanceRules reglas) {
        this.marcaciones = marcaciones;
        this.empleados = empleados;
        this.horarios = horarios;
        this.reglas = reglas;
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
        Set<Long> sinControl = empleados.deEmpresa(companyId).stream()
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
                horario == null ? null : horario.toleranciaMin(), filas);
    }
}
