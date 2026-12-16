package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.ManageEmployeesUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class ManageEmployeesService implements ManageEmployeesUseCase {

    private final EmployeeRepository empleados;
    private final OfficeSiteRepository sedes;
    private final CompanyRepository companies;
    private final RemoteWorkRepository teletrabajo;
    private final AttendanceRules reglas;
    private final EmployeeSessionRepository sesiones;
    private final SecretProtector secretos;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageEmployeesService(EmployeeRepository empleados, EmployeeSessionRepository sesiones,
                                  SecretProtector secretos, OfficeSiteRepository sedes, CompanyRepository companies,
                                  RemoteWorkRepository teletrabajo, AttendanceRules reglas, AuditLog auditoria,
                                  Clock reloj) {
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
        Map<Long, LocalDate> enTeletrabajo = teletrabajo.enTeletrabajoHoy(companyId, reglas.diaDe(reloj.instant()));
        return empleados.deEmpresa(companyId).stream()
                .map(e -> new EmployeeSummary(e.id(), e.codigo(), e.nombre(), e.cargo(), e.activo(), e.pinTemporal(),
                        e.siteId(), e.modo(), enTeletrabajo.get(e.id()), e.controlHorario()))
                .toList();
    }

    @Override
    @Transactional
    public CreatedEmployee crear(Long companyId, Long siteId, PunchMode modo, String codigo, String nombre,
                                 String cargo) {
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
        Employee creado = empleados.guardar(nuevo);
        return new CreatedEmployee(creado.id(), creado.codigo(), creado.nombre(), pin);
    }

    @Override
    @Transactional
    public TemporaryPin restablecerPin(Long companyId, Long employeeId) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        String pin = secretos.nuevoPinTemporal();
        empleados.guardar(empleado.conPinTemporal(secretos.hashPin(pin)));
        // Quien conocía el PIN anterior pierde el acceso en su celular
        sesiones.revokeActive(empleado.id(), reloj.instant(), RevokeReason.PIN_CHANGED);
        return new TemporaryPin(pin);
    }

    @Override
    @Transactional
    public void desactivar(Long companyId, Long employeeId) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        empleados.guardar(empleado.desactivado());
        sesiones.revokeActive(empleado.id(), reloj.instant(), RevokeReason.ADMIN);
    }

    @Override
    @Transactional
    public void reactivar(Long companyId, Long employeeId) {
        empleados.guardar(deLaEmpresa(companyId, employeeId).reactivado());
    }

    /** Bloquea la fila: un cambio de PIN no se cruza con una marcación en curso del mismo empleado. */
    @Override
    @Transactional
    public void cambiarSede(Long companyId, Long employeeId, Long siteId) {
        Employee empleado = deLaEmpresa(companyId, employeeId);
        OfficeSite sede = sedes.deLaEmpresa(companyId, siteId == null ? -1L : siteId)
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
        if (!sede.activa()) {
            throw new DomainException(CoreError.SEDE_INACTIVA);
        }
        exigirUbicacionSiMarcaDesdeSuPc(empleado.modo(), sede);
        empleados.guardar(empleado.enSede(siteId));
    }

    @Override
    @Transactional
    public void cambiarModo(Long companyId, Long employeeId, PunchMode modo) {
        Employee empleado = deLaEmpresa(companyId, employeeId).conModo(modo);   // valida que venga
        OfficeSite sede = sedes.deLaEmpresa(companyId, empleado.siteId())
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
        exigirUbicacionSiMarcaDesdeSuPc(modo, sede);
        empleados.guardar(empleado);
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
        auditoria.registrar(AuditEntry.nueva(companyId, quien, AuditEntry.CONTROL_HORARIO_CAMBIADO,
                AuditEntry.EMPLEADO, empleado.id(),
                Map.of("attendanceControl", new AuditEntry.Change(empleado.controlHorario(), controlado),
                        "employee", new AuditEntry.Change(null, empleado.codigo() + " · " + empleado.nombre())),
                ip, reloj.instant()));
    }

    /** Quien marca desde su PC necesita que su sede tenga ubicación: si no, todo quedaría «fuera de zona». */
    private static void exigirUbicacionSiMarcaDesdeSuPc(PunchMode modo, OfficeSite sede) {
        if (modo == PunchMode.DESK && !sede.tieneUbicacion()) {
            throw new DomainException(CoreError.SEDE_SIN_UBICACION);
        }
    }

    private Employee deLaEmpresa(Long companyId, Long employeeId) {
        return empleados.porIdParaMarcar(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
    }
}
