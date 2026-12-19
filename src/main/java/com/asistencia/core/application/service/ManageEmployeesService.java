package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.EmploymentPeriodRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.EmploymentPeriod;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class ManageEmployeesService implements ManageEmployeesUseCase {

    private final EmployeeRepository empleados;
    private final OfficeSiteRepository sedes;
    private final CompanyRepository companies;
    private final RemoteWorkRepository teletrabajo;
    private final AttendanceRules reglas;
    private final EmployeeSessionRepository sesiones;
    private final SecretProtector secretos;
    private final EmploymentPeriodRepository periodos;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageEmployeesService(EmployeeRepository empleados, EmployeeSessionRepository sesiones,
                                  SecretProtector secretos, OfficeSiteRepository sedes, CompanyRepository companies,
                                  RemoteWorkRepository teletrabajo, EmploymentPeriodRepository periodos,
                                  AttendanceRules reglas, AuditLog auditoria, Clock reloj) {
        this.periodos = periodos;
        this.auditoria = auditoria;
        this.teletrabajo = teletrabajo;
        this.reglas = reglas;
        this.empleados = empleados;
        this.sedes = sedes;
        this.companies = companies;
        this.sesiones = sesiones;
        this.secretos = secretos;
        this.reloj = reloj;
    }

    @Override
    public List<EmployeeSummary> listar(Long companyId) {
        Map<Long, LocalDate> enTeletrabajo = teletrabajo.enTeletrabajoHoy(companyId, hoy());
        Map<Long, EmploymentHistory> historias = periodos.historiasDeEmpresa(companyId);
        return empleados.deEmpresa(companyId).stream()
                .map(e -> {
                    Optional<EmploymentPeriod> ultimo = Optional.ofNullable(historias.get(e.id()))
                            .flatMap(EmploymentHistory::ultimo);
                    return new EmployeeSummary(e.id(), e.codigo(), e.nombre(), e.cargo(), e.activo(), e.pinTemporal(),
                            e.siteId(), e.modo(), enTeletrabajo.get(e.id()), e.controlHorario(),
                            ultimo.map(EmploymentPeriod::desde).orElse(null),
                            ultimo.map(EmploymentPeriod::hasta).orElse(null));
                })
                .toList();
    }

    @Override
    public List<EmploymentPeriodView> historialLaboral(Long companyId, Long employeeId) {
        Employee empleado = deLaEmpresaParaLeer(companyId, employeeId);
        return periodos.historiaDe(empleado.id()).periodos().stream()
                .map(p -> new EmploymentPeriodView(p.id(), p.desde(), p.hasta()))
                .toList();
    }

    @Override
    @Transactional
    public CreatedEmployee crear(Long companyId, Long siteId, PunchMode modo, String codigo, String nombre,
                                 String cargo, LocalDate fechaIngreso, Actor quien, String ip) {
        String pin = secretos.nuevoPinTemporal();
        OfficeSite sede = (siteId == null ? sedes.principalDe(companyId) : sedes.deLaEmpresa(companyId, siteId))
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
        if (!sede.activa()) {
            throw new DomainException(CoreError.SEDE_INACTIVA);
        }
        PunchMode forma = modo != null ? modo : companies.byId(companyId)
                .orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA)).punchMode();
        exigirUbicacionSiMarcaDesdeSuPc(forma, sede);
        Employee nuevo = Employee.nuevo(companyId, sede.id(), forma, codigo, nombre, cargo, secretos.hashPin(pin));
        if (empleados.porCodigo(companyId, nuevo.codigo()).isPresent()) {
            throw new DomainException(CoreError.CODIGO_YA_REGISTRADO);
        }
        LocalDate hoy = hoy();
        LocalDate ingreso = fechaIngreso == null ? hoy : fechaIngreso;
        Employee creado = empleados.guardar(nuevo);
        // Una fecha fuera de rango lanza aquí y la transacción deshace también el alta
        periodos.guardar(EmploymentHistory.ingreso(companyId, creado.id(), ingreso, hoy), reloj.instant());
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("startDate", Change.nuevo(ingreso.toString()));
        if (creado.cargo() != null) {
            cambios.put("position", Change.nuevo(creado.cargo()));
        }
        cambios.put("site", Change.nuevo(sede.nombre()));
        cambios.put("punchMode", Change.nuevo(creado.modo().name()));
        auditar(companyId, quien, ip, CoreAuditAction.EMPLOYEE_CREATED, creado, cambios);
        return new CreatedEmployee(creado.id(), creado.codigo(), creado.nombre(), pin);
    }

    @Override
    @Transactional
    public TemporaryPin restablecerPin(Long companyId, Long employeeId, Actor quien, String ip) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        String pin = secretos.nuevoPinTemporal();
        empleados.guardar(empleado.conPinTemporal(secretos.hashPin(pin)));
        // Quien conocía el PIN anterior pierde el acceso en su celular
        sesiones.revokeActive(empleado.id(), reloj.instant(), RevokeReason.PIN_CHANGED);
        auditar(companyId, quien, ip, CoreAuditAction.EMPLOYEE_PIN_RESET, empleado, Map.of());   // el PIN nunca
        return new TemporaryPin(pin);
    }

    @Override
    @Transactional
    public void desactivar(Long companyId, Long employeeId, LocalDate fechaBaja, Actor quien, String ip) {
        Employee empleado = deLaEmpresa(companyId, employeeId);   // bloquea la fila: una baja a la vez
        LocalDate hoy = hoy();
        LocalDate fin = fechaBaja == null ? hoy : fechaBaja;
        EmploymentPeriod cerrado = periodos.historiaDe(empleado.id()).baja(fin, hoy);
        periodos.guardar(cerrado, reloj.instant());
        empleados.guardar(empleado.desactivado());
        sesiones.revokeActive(empleado.id(), reloj.instant(), RevokeReason.ADMIN);
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("active", new Change(empleado.activo(), false));
        cambios.put("endDate", Change.nuevo(fin.toString()));
        auditar(companyId, quien, ip, CoreAuditAction.EMPLOYEE_DEACTIVATED, empleado, cambios);
    }

    @Override
    @Transactional
    public void reactivar(Long companyId, Long employeeId, LocalDate fechaReingreso, Actor quien, String ip) {
        Employee empleado = deLaEmpresa(companyId, employeeId);   // bloquea la fila: no se cruzan períodos
        LocalDate hoy = hoy();
        LocalDate desde = fechaReingreso == null ? hoy : fechaReingreso;
        EmploymentPeriod abierto = periodos.historiaDe(empleado.id()).reingreso(companyId, empleado.id(), desde, hoy);
        periodos.guardar(abierto, reloj.instant());
        empleados.guardar(empleado.reactivado());
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("active", new Change(empleado.activo(), true));
        // Si reabrió su período (sin hueco), rige desde su ingreso de antes; si no, desde la fecha nueva
        cambios.put("startDate", Change.nuevo(abierto.desde().toString()));
        auditar(companyId, quien, ip, CoreAuditAction.EMPLOYEE_REACTIVATED, empleado, cambios);
    }

    /** Bloquea la fila: un cambio de PIN no se cruza con una marcación en curso del mismo empleado. */
    @Override
    @Transactional
    public void cambiarSede(Long companyId, Long employeeId, Long siteId, Actor quien, String ip) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        OfficeSite sede = sedes.deLaEmpresa(companyId, siteId == null ? -1L : siteId)
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
        if (!sede.activa()) {
            throw new DomainException(CoreError.SEDE_INACTIVA);
        }
        exigirUbicacionSiMarcaDesdeSuPc(empleado.modo(), sede);
        if (sede.id().equals(empleado.siteId())) {
            return;   // ya estaba ahí: nada que guardar ni que auditar
        }
        String anterior = sedes.deLaEmpresa(companyId, empleado.siteId()).map(OfficeSite::nombre).orElse(null);
        empleados.guardar(empleado.enSede(siteId));
        auditar(companyId, quien, ip, CoreAuditAction.EMPLOYEE_SITE_CHANGED, empleado,
                Map.of("site", new Change(anterior, sede.nombre())));
    }

    @Override
    @Transactional
    public void cambiarModo(Long companyId, Long employeeId, PunchMode modo, Actor quien, String ip) {
        Employee antes = deLaEmpresa(companyId, employeeId);
        Employee empleado = antes.conModo(modo);   // valida que venga
        OfficeSite sede = sedes.deLaEmpresa(companyId, empleado.siteId())
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
        exigirUbicacionSiMarcaDesdeSuPc(modo, sede);
        if (antes.modo() == modo) {
            return;   // ya marcaba así: nada que guardar ni que auditar
        }
        empleados.guardar(empleado);
        auditar(companyId, quien, ip, CoreAuditAction.EMPLOYEE_PUNCH_MODE_CHANGED, antes,
                Map.of("punchMode", new Change(antes.modo().name(), modo.name())));
        if (modo == PunchMode.TABLET) {
            // La PC ya no le sirve: su sesión ahí se cierra (la del celular sigue, ahora muestra su QR)
            sesiones.revokeActive(empleado.id(), Channel.DESK, reloj.instant(), RevokeReason.ADMIN);
        }
    }

    @Override
    @Transactional
    public void cambiarControlHorario(Long companyId, Long employeeId, Boolean controlado, Actor quien, String ip) {
        if (controlado == null) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        Employee empleado = deLaEmpresa(companyId, employeeId);
        if (empleado.controlHorario() == controlado) {
            return;   // sin cambios: nada que guardar ni que auditar
        }
        empleados.guardar(empleado.conControlHorario(controlado));
        auditar(companyId, quien, ip, CoreAuditAction.EMPLOYEE_ATTENDANCE_CONTROL_CHANGED, empleado,
                Map.of("attendanceControl", new Change(empleado.controlHorario(), controlado)));
    }

    /** Toda fila de un empleado lleva primero a quién le tocó (una copia: el acta no cambia si lo renombran). */
    private void auditar(Long companyId, Actor quien, String ip, CoreAuditAction accion, Employee empleado,
                         Map<String, Change> cambios) {
        Map<String, Change> conEmpleado = new LinkedHashMap<>();
        conEmpleado.put("employee", Change.nuevo(empleado.codigo() + " · " + empleado.nombre()));
        conEmpleado.putAll(cambios);
        auditoria.registrar(AuditEntry.nueva(companyId, quien, accion, empleado.id(), empleado.id(), conEmpleado, ip,
                reloj.instant()));
    }

    /** Quien marca desde su PC necesita que su sede tenga ubicación: si no, todo quedaría «fuera de zona». */
    private static void exigirUbicacionSiMarcaDesdeSuPc(PunchMode modo, OfficeSite sede) {
        if (modo == PunchMode.DESK && !sede.tieneUbicacion()) {
            throw new DomainException(CoreError.SEDE_SIN_UBICACION);
        }
    }

    private LocalDate hoy() {
        return reglas.diaDe(reloj.instant());
    }

    /** Solo lectura: sin bloqueo (un bloqueo exige transacción, y leer no la necesita). */
    private Employee deLaEmpresaParaLeer(Long companyId, Long employeeId) {
        return empleados.porId(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
    }

    /** Bloquea la fila: los cambios de un mismo empleado van en fila. Solo dentro de una transacción. */
    private Employee deLaEmpresa(Long companyId, Long employeeId) {
        return empleados.porIdParaMarcar(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
    }
}
