package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.AttendanceSummaryUseCase;
import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.application.port.out.HolidayRepository;
import com.asistencia.core.application.port.out.LeaveRequestRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.WorkScheduleRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.EmploymentPeriod;
import com.asistencia.core.domain.model.Holiday;
import com.asistencia.core.domain.model.LeaveRequest;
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
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class AttendanceSummaryService implements AttendanceSummaryUseCase {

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

    public AttendanceSummaryService(PunchRepository marcaciones, EmployeeRepository empleados,
                                    WorkScheduleRepository horarios, EmploymentPeriodRepository periodos,
                                    HolidayRepository feriados, LeaveRequestRepository permisos,
                                    AttendanceRules reglas, Clock reloj) {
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
        Set<LocalDate> feriadosDelPeriodo = feriados.entre(companyId, desde, hasta).stream()
                .map(Holiday::fecha)
                .collect(Collectors.toSet());
        Map<Long, List<LeaveRequest>> permisosDe = permisos.aprobadosEntre(companyId, desde, hasta).stream()
                .collect(Collectors.groupingBy(LeaveRequest::employeeId));
        Map<Long, EmploymentHistory> historias = periodos.historiasDeEmpresa(companyId);

        // Las marcas del período y de la madrugada siguiente: una jornada que cruza la medianoche es del día de su
        // ENTRADA, así que su SALIDA puede caer el día después del último
        Map<Long, List<PunchTime>> marcasDe = marcaciones
                .registrosEntre(companyId, reglas.inicioDe(desde), reglas.finDe(hasta.plusDays(1))).stream()
                .collect(Collectors.groupingBy(DailyRecord::empleadoId,
                        Collectors.mapping(r -> new PunchTime(r.tipo(), r.fechaHora()), Collectors.toList())));
        Instant ahora = reloj.instant();

        List<EmployeeSummary> filas = empleados.deEmpresa(companyId).stream()
                // Quien trabajó algún día del período, aunque hoy esté de baja: sus novedades también se pagan
                .filter(e -> dias.stream().anyMatch(historias.getOrDefault(e.id(), SIN_PERIODOS)::trabajaba))
                .sorted(Comparator.comparing(Employee::nombre))
                .map(e -> {
                    EmploymentHistory historia = historias.getOrDefault(e.id(), SIN_PERIODOS);
                    Person persona = new Person(e.id(), e.controlHorario(), historia,
                            permisosDe.getOrDefault(e.id(), List.of()));
                    Summary s = resumen.resumir(persona, dias, horarioDelDia::get, feriadosDelPeriodo,
                            marcasDe.getOrDefault(e.id(), List.of()), ahora);
                    LocalDate baja = e.activo() ? null : historia.ultimo().map(EmploymentPeriod::hasta).orElse(null);
                    return new EmployeeSummary(e.id(), e.codigo(), e.nombre(), e.siteId(), e.controlHorario(),
                            e.activo(), baja, s.workingDays(), s.attendedDays(), s.justifiedDays(), s.absentDays(),
                            s.pendingDays(), s.restDaysWorked(), s.lateCount(), s.lateMinutes(),
                            s.incompleteWorkdays(), s.workedMinutes());
                })
                .toList();
        return new PeriodSummary(desde, hasta, !horarioDelDia.isEmpty(), filas);
    }
}
