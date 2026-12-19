package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.ManagePunchCorrectionsUseCase;
import com.asistencia.core.application.port.out.AdministratorRepository;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.application.port.out.PunchCorrectionRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.PunchRepository.CorrectablePunch;
import com.asistencia.core.application.port.out.PunchRepository.PunchRef;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.ActorType;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchCorrection.Reason;
import com.asistencia.core.domain.model.PunchCorrection;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class ManagePunchCorrectionsService implements ManagePunchCorrectionsUseCase {

    private final PunchRepository marcaciones;
    private final PunchCorrectionRepository correcciones;
    private final EmployeeRepository empleados;
    private final EmploymentPeriodRepository periodos;
    private final AdministratorRepository administradoras;
    private final AttendanceRules reglas;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManagePunchCorrectionsService(PunchRepository marcaciones, PunchCorrectionRepository correcciones,
                                         EmployeeRepository empleados, EmploymentPeriodRepository periodos,
                                         AdministratorRepository administradoras, AttendanceRules reglas,
                                         AuditLog auditoria, Clock reloj) {
        this.marcaciones = marcaciones;
        this.correcciones = correcciones;
        this.empleados = empleados;
        this.periodos = periodos;
        this.administradoras = administradoras;
        this.reglas = reglas;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public List<PunchView> delDia(Long companyId, Long employeeId, LocalDate dia) {
        Employee empleado = empleados.porId(employeeId == null ? -1L : employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        if (dia == null) {
            throw new DomainException(CoreError.CORRECCION_NO_VALIDA);
        }
        return marcaciones.delEmpleadoEntre(empleado.id(), reglas.inicioDe(dia), reglas.finDe(dia)).stream()
                .map(ManagePunchCorrectionsService::vista)
                .toList();
    }

    @Override
    @Transactional
    public PunchView agregar(Long companyId, Long employeeId, LocalDate dia, LocalTime hora, PunchType tipo,
                             Reason motivo, String nota, Actor quien, String ip) {
        Employee empleado = bloqueado(companyId, employeeId);   // en fila con las marcaciones en curso
        Instant ahora = reloj.instant();
        Instant momento = dia == null || hora == null ? null
                : LocalDateTime.of(dia, hora).atZone(reglas.zonaHoraria()).toInstant();
        boolean trabajaba = dia != null && periodos.historiaDe(empleado.id()).trabajaba(dia);
        PunchCorrection correccion = correcciones.guardar(PunchCorrection.agregarDesdePanel(companyId, empleado.id(),
                tipo, momento, motivo, nota, quien.id(), autocorreccion(companyId, empleado.id(), quien), trabajaba,
                ahora, reglas.zonaHoraria()));
        Punch manual = marcaciones.guardar(Punch.manual(companyId, empleado.id(), tipo, momento, ip == null ? "-" : ip,
                correccion.id()));
        correcciones.guardar(correccion.conMarcacion(manual.id()));
        auditar(companyId, quien, ip, CoreAuditAction.PUNCH_ADDED_MANUAL, manual.id(), empleado, correccion,
                Change.nuevo(tipo.name()), Change.nuevo(local(momento)));
        return new PunchView(manual.id(), tipo, momento, manual.origen(), false, false, motivo,
                correccion.autocorreccion());
    }

    @Override
    @Transactional
    public void anular(Long companyId, Long punchId, Reason motivo, String nota, Actor quien, String ip) {
        Long id = punchId == null ? -1L : punchId;
        PunchRef antes = marcaciones.deLaEmpresa(companyId, id)
                .orElseThrow(() -> new DomainException(CoreError.MARCACION_NO_ENCONTRADA));
        Employee empleado = bloqueado(companyId, antes.empleadoId());
        // Se vuelve a leer DESPUÉS del bloqueo: si otra ADMIN la anuló mientras esperábamos, aquí ya se ve
        PunchRef marca = marcaciones.deLaEmpresa(companyId, id)
                .orElseThrow(() -> new DomainException(CoreError.MARCACION_NO_ENCONTRADA));
        if (marca.anulada()) {
            throw new DomainException(CoreError.MARCACION_YA_ANULADA);
        }
        PunchCorrection correccion = correcciones.guardar(PunchCorrection.anularDesdePanel(companyId, empleado.id(),
                marca.id(), marca.fechaHora(), motivo, nota, quien.id(), autocorreccion(companyId, empleado.id(), quien),
                reloj.instant(), reglas.zonaHoraria()));
        // Segundo candado: si no cambió ninguna fila, alguien se adelantó; se deshace todo (corrección incluida)
        if (!marcaciones.anular(marca.id(), correccion.id())) {
            throw new DomainException(CoreError.MARCACION_YA_ANULADA);
        }
        auditar(companyId, quien, ip, CoreAuditAction.PUNCH_ANNULLED, marca.id(), empleado, correccion,
                Change.quitado(marca.tipo().name()), Change.quitado(local(marca.fechaHora())));
    }

    /**
     * ¿Se corrige a sí misma? Si hay otra ADMIN activa, no puede (que lo haga ella). Si es la única, se permite y
     * queda marcado como autocorrección.
     */
    private boolean autocorreccion(Long companyId, Long employeeId, Actor quien) {
        if (quien.tipo() != ActorType.ADMIN) {
            return false;
        }
        boolean esElla = administradoras.porId(quien.id()).map(a -> a.esElEmpleado(employeeId)).orElse(false);
        if (!esElla) {
            return false;
        }
        boolean hayOtraAdmin = administradoras.deEmpresa(companyId).stream()
                // Otra ADMIN que de verdad puede entrar (activa y con su cuenta activada)
                .anyMatch(a -> !a.id().equals(quien.id()) && a.esAdministradoraActiva() && a.estaActivada());
        if (hayOtraAdmin) {
            throw new DomainException(CoreError.AUTOCORRECCION_NO_PERMITIDA);
        }
        return true;
    }

    private Employee bloqueado(Long companyId, Long employeeId) {
        return empleados.porIdParaMarcar(employeeId == null ? -1L : employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
    }

    /** Tipo, hora local, motivo y si fue autocorrección; la nota nunca (texto libre). */
    private void auditar(Long companyId, Actor quien, String ip, CoreAuditAction accion, Long marcacionId,
                         Employee empleado, PunchCorrection correccion, Change tipo, Change momento) {
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("employee", Change.nuevo(empleado.codigo() + " · " + empleado.nombre()));
        cambios.put("punchType", tipo);
        cambios.put("at", momento);
        cambios.put("reason", Change.nuevo(correccion.motivo().name()));
        if (correccion.autocorreccion()) {
            cambios.put("selfCorrection", Change.nuevo(true));
        }
        auditoria.registrar(AuditEntry.nueva(companyId, quien, accion, marcacionId, empleado.id(), cambios, ip,
                reloj.instant()));
    }

    /** «2026-12-17T17:00» en la hora de la empresa. */
    private String local(Instant momento) {
        return LocalDateTime.ofInstant(momento, reglas.zonaHoraria()).withSecond(0).withNano(0).toString();
    }

    private static PunchView vista(CorrectablePunch m) {
        return new PunchView(m.id(), m.tipo(), m.fechaHora(), m.origen(), m.conFoto(), m.anulada(), m.motivo(),
                m.autocorreccion());
    }
}
