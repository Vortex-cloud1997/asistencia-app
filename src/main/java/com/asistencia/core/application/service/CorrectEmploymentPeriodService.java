package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.CorrectEmploymentPeriodUseCase;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase.EmploymentPeriodView;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.application.port.out.LeaveRequestRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.PunchRepository.RawFilter;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.EmploymentPeriod;
import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.Workday;
import com.asistencia.core.domain.service.WorkdayAssembler;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class CorrectEmploymentPeriodService implements CorrectEmploymentPeriodUseCase {

    private final EmployeeRepository empleados;
    private final EmploymentPeriodRepository periodos;
    private final PunchRepository marcaciones;
    private final LeaveRequestRepository permisos;
    private final AttendanceRules reglas;
    private final AuditLog auditoria;
    private final Clock reloj;
    private final WorkdayAssembler jornadas;

    public CorrectEmploymentPeriodService(EmployeeRepository empleados, EmploymentPeriodRepository periodos,
                                          PunchRepository marcaciones, LeaveRequestRepository permisos,
                                          AttendanceRules reglas, AuditLog auditoria, Clock reloj) {
        this.empleados = empleados;
        this.periodos = periodos;
        this.marcaciones = marcaciones;
        this.permisos = permisos;
        this.reglas = reglas;
        this.auditoria = auditoria;
        this.reloj = reloj;
        // La misma regla de jornadas que los reportes: una jornada es del día de su ENTRADA
        this.jornadas = new WorkdayAssembler(reglas.pausaMaximaJornada(), reglas.zonaHoraria());
    }

    @Override
    @Transactional
    public List<EmploymentPeriodView> corregir(Long companyId, Long employeeId, Long periodId, LocalDate desde,
                                               LocalDate hasta, Actor quien, String ip) {
        // Bloqueado: la corrección no se cruza con una marca, una baja o un permiso que lleguen a la vez
        Employee empleado = empleados.porIdParaMarcar(employeeId == null ? -1L : employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        EmploymentHistory historia = periodos.historiaDe(empleado.id());
        EmploymentPeriod actual = historia.porId(periodId)
                .orElseThrow(() -> new DomainException(CoreError.PERIODO_LABORAL_NO_ENCONTRADO));
        if (Objects.equals(actual.desde(), desde) && Objects.equals(actual.hasta(), hasta)) {
            return vista(historia);   // nada que corregir ni que auditar
        }
        Instant ahora = reloj.instant();
        LocalDate hoy = reglas.diaDe(ahora);

        // Las jornadas entre las fechas viejas y las nuevas, hasta la madrugada siguiente (turno nocturno)
        LocalDate primerDia = desde == null || actual.desde().isBefore(desde) ? actual.desde() : desde;
        LocalDate ultimoDia = ultimo(actual.hasta(), hasta, hoy);
        List<PunchTime> marcas = marcaciones.crudasEntre(companyId, reglas.inicioDe(primerDia),
                        reglas.finDe(ultimoDia.plusDays(1)), new RawFilter(empleado.id(), null, false)).stream()
                .map(m -> new PunchTime(m.tipo(), m.fechaHora()))
                .toList();
        Set<LocalDate> diasConJornada = jornadas.armar(marcas).stream()
                .map(Workday::fecha)
                .collect(Collectors.toSet());

        EmploymentPeriod corregido = historia.correccion(periodId, desde, hasta, hoy, diasConJornada,
                permisos.delEmpleadoDesde(empleado.id(), primerDia));
        periodos.guardar(corregido, ahora);

        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("employee", Change.nuevo(empleado.codigo() + " · " + empleado.nombre()));
        if (!actual.desde().equals(corregido.desde())) {
            cambios.put("startDate", new Change(actual.desde().toString(), corregido.desde().toString()));
        }
        if (!Objects.equals(actual.hasta(), corregido.hasta())) {
            cambios.put("endDate", new Change(texto(actual.hasta()), texto(corregido.hasta())));
        }
        auditoria.registrar(AuditEntry.nueva(companyId, quien, CoreAuditAction.EMPLOYMENT_PERIOD_CORRECTED,
                empleado.id(), empleado.id(), cambios, ip, ahora));
        return vista(periodos.historiaDe(empleado.id()));
    }

    /** «2026-12-20», o null si no hay fecha (nunca el texto «null» en la bitácora). */
    private static String texto(LocalDate dia) {
        return dia == null ? null : dia.toString();
    }

    /** El día más tardío entre el fin viejo y el nuevo (hoy, si el período sigue abierto). */
    private static LocalDate ultimo(LocalDate finViejo, LocalDate finNuevo, LocalDate hoy) {
        LocalDate a = finViejo == null ? hoy : finViejo;
        LocalDate b = finNuevo == null ? hoy : finNuevo;
        return a.isAfter(b) ? a : b;
    }

    private static List<EmploymentPeriodView> vista(EmploymentHistory historia) {
        return historia.periodos().stream()
                .map(p -> new EmploymentPeriodView(p.id(), p.desde(), p.hasta()))
                .toList();
    }
}
