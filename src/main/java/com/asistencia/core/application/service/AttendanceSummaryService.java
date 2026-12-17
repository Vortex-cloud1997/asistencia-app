package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.AttendanceSummaryUseCase;
import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.WorkScheduleRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.service.AttendanceSummarizer;
import com.asistencia.core.domain.service.AttendanceSummarizer.Person;
import com.asistencia.core.domain.service.AttendanceSummarizer.Summary;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@ApplicationScoped
public class AttendanceSummaryService implements AttendanceSummaryUseCase {

    private final PunchRepository marcaciones;
    private final EmployeeRepository empleados;
    private final WorkScheduleRepository horarios;
    private final AttendanceRules reglas;
    private final Clock reloj;
    private final AttendanceSummarizer resumen;

    public AttendanceSummaryService(PunchRepository marcaciones, EmployeeRepository empleados,
                                    WorkScheduleRepository horarios, AttendanceRules reglas, Clock reloj) {
        this.marcaciones = marcaciones;
        this.empleados = empleados;
        this.horarios = horarios;
        this.reglas = reglas;
        this.reloj = reloj;
        this.resumen = new AttendanceSummarizer(reglas.pausaMaximaJornada(), reglas.zonaHoraria());
    }

    @Override
    public PeriodSummary delPeriodo(Long companyId, LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)
                || ChronoUnit.DAYS.between(desde, hasta) + 1 > DIAS_MAXIMOS) {
            throw new DomainException(CoreError.PERIODO_NO_VALIDO);
        }
        List<LocalDate> dias = desde.datesUntil(hasta.plusDays(1)).toList();

        // El horario de cada día (una consulta por día: como mucho 62)
        Map<LocalDate, WorkSchedule> horarioDelDia = new HashMap<>();
        for (LocalDate dia : dias) {
            horarios.vigenteEl(companyId, dia).ifPresent(h -> horarioDelDia.put(dia, h));
        }

        // Las marcas del período y de la madrugada siguiente: una jornada que cruza la medianoche es del día de su
        // ENTRADA, así que su SALIDA puede caer el día después del último
        Map<Long, List<PunchTime>> marcasDe = marcaciones
                .registrosEntre(companyId, reglas.inicioDe(desde), reglas.finDe(hasta.plusDays(1))).stream()
                .collect(Collectors.groupingBy(DailyRecord::empleadoId,
                        Collectors.mapping(r -> new PunchTime(r.tipo(), r.fechaHora()), Collectors.toList())));
        Map<Long, Instant> primeras = marcaciones.primerasMarcaciones(companyId);
        Instant ahora = reloj.instant();

        List<EmployeeSummary> filas = empleados.deEmpresa(companyId).stream()
                .filter(Employee::activo)
                .sorted(Comparator.comparing(Employee::nombre))
                .map(e -> {
                    Instant primera = primeras.get(e.id());
                    Person persona = new Person(e.id(), e.controlHorario(), primera == null ? null : reglas.diaDe(primera));
                    Summary s = resumen.resumir(persona, dias, horarioDelDia::get,
                            marcasDe.getOrDefault(e.id(), List.of()), ahora);
                    return new EmployeeSummary(e.id(), e.codigo(), e.nombre(), e.siteId(), e.controlHorario(),
                            s.workingDays(), s.daysWithEntry(), s.daysWithoutPunch(), s.lateCount(), s.lateMinutes(),
                            s.incompleteWorkdays(), s.workedMinutes());
                })
                .toList();
        return new PeriodSummary(desde, hasta, !horarioDelDia.isEmpty(), filas);
    }
}
