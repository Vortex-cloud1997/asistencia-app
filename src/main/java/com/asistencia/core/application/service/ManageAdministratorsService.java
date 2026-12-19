package com.asistencia.core.application.service;

import com.asistencia.core.application.AdminRules;
import com.asistencia.core.application.port.in.CompanyAdministratorsUseCase;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase;
import com.asistencia.core.application.port.out.AccessLinkRepository;
import com.asistencia.core.application.port.out.AdministratorRepository;
import com.asistencia.core.application.port.out.AdministratorSessionRepository;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AccessLink.Purpose;
import com.asistencia.core.domain.model.AccessLink;
import com.asistencia.core.domain.model.Administrator.Role;
import com.asistencia.core.domain.model.Administrator;
import com.asistencia.core.domain.model.AdministratorSession.RevokeReason;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.Company;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@ApplicationScoped
/** Alta y baja de administradoras: por el operador ({@link ManageAdministratorsUseCase}) y desde el panel
 *  ({@link CompanyAdministratorsUseCase}). Las dos comparten el alta, los enlaces y la baja. */
public class ManageAdministratorsService implements ManageAdministratorsUseCase, CompanyAdministratorsUseCase {

    private final CompanyRepository companies;
    private final AdministratorRepository administradoras;
    private final AdministratorSessionRepository sesiones;
    private final AccessLinkRepository enlaces;
    private final SecretProtector secretos;
    private final AdminRules reglas;
    private final EmployeeRepository empleados;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageAdministratorsService(CompanyRepository companies, AdministratorRepository administradoras,
                                       AdministratorSessionRepository sesiones, AccessLinkRepository enlaces,
                                       SecretProtector secretos, AdminRules reglas, EmployeeRepository empleados,
                                       AuditLog auditoria, Clock reloj) {
        this.empleados = empleados;
        this.auditoria = auditoria;
        this.companies = companies;
        this.administradoras = administradoras;
        this.sesiones = sesiones;
        this.enlaces = enlaces;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    // ---------- Operador ----------
    @Override
    @Transactional
    public CreatedAdministrator crear(String codigoEmpresa, String nombre, String correo, Actor quien, String ip) {
        Company company = companies.byCode(codigoEmpresa)
                .orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
        return alta(company.id(), nombre, correo, Role.ADMIN, quien, ip);
    }

    @Override
    @Transactional
    public IssuedLink nuevoEnlace(Long administratorId, Actor quien, String ip) {
        return enlaceNuevo(buscar(administratorId), quien, ip);
    }

    @Override
    @Transactional
    public void desactivar(Long administratorId, Actor quien, String ip) {
        darDeBaja(buscar(administratorId), quien, ip);
    }

    // ---------- Panel (empresa de la sesión) ----------
    @Override
    public List<AdministratorSummary> listar(Long companyId) {
        return administradoras.deEmpresa(companyId).stream()
                .map(a -> new AdministratorSummary(a.id(), a.nombre(), a.correo(), a.rol().name(), a.activa(),
                        a.estaActivada(), a.employeeId()))
                .toList();
    }

    @Override
    @Transactional
    public CreatedAdministrator crear(Long companyId, String nombre, String correo, String rol, Actor quien,
                                      String ip) {
        return alta(companyId, nombre, correo, Role.desde(rol), quien, ip);
    }

    @Override
    @Transactional
    public void cambiarRol(Long companyId, Long administratorId, String rol, Actor quien, String ip) {
        Role nuevo = Role.desde(rol);
        Administrator administradora = deLaEmpresa(companyId, administratorId);
        exigirQueNoSeaElla(quien, administratorId);
        Role anterior = administradora.rol();
        if (anterior == nuevo) {
            return;   // ya tenía ese rol: nada que guardar ni que auditar
        }
        if (administradora.esAdministradoraActiva() && nuevo != Role.ADMIN) {
            exigirOtraAdmin(companyId, administratorId);
        }
        administradora.cambiarRol(nuevo);
        administradoras.guardar(administradora);
        auditar(administradora, CoreAuditAction.ADMINISTRATOR_ROLE_CHANGED, quien, ip,
                Map.of("role", new Change(anterior.name(), nuevo.name())));
    }

    @Override
    @Transactional
    public void desactivar(Long companyId, Long administratorId, Actor quien, String ip) {
        Administrator administradora = deLaEmpresa(companyId, administratorId);
        exigirQueNoSeaElla(quien, administratorId);
        if (administradora.esAdministradoraActiva()) {
            exigirOtraAdmin(companyId, administratorId);
        }
        darDeBaja(administradora, quien, ip);
    }

    @Override
    @Transactional
    public IssuedLink nuevoEnlace(Long companyId, Long administratorId, Actor quien, String ip) {
        return enlaceNuevo(deLaEmpresa(companyId, administratorId), quien, ip);
    }

    @Override
    @Transactional
    public void vincularEmpleado(Long companyId, Long administratorId, Long employeeId, Actor quien, String ip) {
        Administrator administradora = deLaEmpresa(companyId, administratorId);
        Employee nuevo = employeeId == null ? null : empleados.porId(employeeId)
                .filter(e -> e.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        if (Objects.equals(administradora.employeeId(), employeeId)) {
            return;   // ya era así: nada que guardar ni que auditar
        }
        // El control solo se endurece: una puede vincularse a sí misma, pero no quitarse ni cambiarse el vínculo.
        // Si no, bastaría con desvincularse para corregir sus propias marcas como si fueran de otra persona.
        if (quien.esAdministradora(administratorId) && administradora.employeeId() != null) {
            throw new DomainException(CoreError.VINCULO_PROPIO);
        }
        boolean otraLoTiene = nuevo != null && administradoras.deEmpresa(companyId).stream()
                .anyMatch(a -> !a.id().equals(administratorId) && a.esElEmpleado(employeeId));
        if (otraLoTiene) {
            throw new DomainException(CoreError.EMPLEADO_YA_VINCULADO);
        }
        Employee anterior = administradora.employeeId() == null ? null
                : empleados.porId(administradora.employeeId()).orElse(null);
        administradora.vincularEmpleado(employeeId);
        administradoras.guardar(administradora);
        auditar(administradora, CoreAuditAction.ADMINISTRATOR_EMPLOYEE_LINKED, quien, ip,
                Map.of("sameAsEmployee", new Change(nombreDe(anterior), nombreDe(nuevo))));
    }

    private static String nombreDe(Employee e) {
        return e == null ? null : e.codigo() + " · " + e.nombre();
    }

    // ---------- Comunes ----------
    private CreatedAdministrator alta(Long companyId, String nombre, String correo, Role rol, Actor quien, String ip) {
        Instant ahora = reloj.instant();
        Administrator nueva = Administrator.nueva(companyId, nombre, correo, rol, ahora);
        if (administradoras.porCorreo(nueva.correo()).isPresent()) {
            throw new DomainException(CoreError.CORREO_YA_REGISTRADO);
        }
        Administrator guardada = administradoras.guardar(nueva);
        IssuedLink enlace = emitir(guardada.id(), Purpose.ACTIVATE, ahora);
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("email", Change.nuevo(guardada.correo()));
        cambios.put("role", Change.nuevo(guardada.rol().name()));
        auditar(guardada, CoreAuditAction.ADMINISTRATOR_CREATED, quien, ip, cambios);
        return new CreatedAdministrator(guardada.id(), guardada.nombre(), guardada.correo(), enlace.link(),
                enlace.expiresAt());
    }

    /** La bitácora anota para qué es el enlace (activar o restablecer), nunca el enlace. */
    private IssuedLink enlaceNuevo(Administrator administradora, Actor quien, String ip) {
        Purpose proposito = administradora.estaActivada() ? Purpose.RESET : Purpose.ACTIVATE;
        IssuedLink enlace = emitir(administradora.id(), proposito, reloj.instant());
        auditar(administradora, CoreAuditAction.ADMINISTRATOR_ACCESS_LINK_ISSUED, quien, ip,
                Map.of("purpose", Change.nuevo(proposito.name())));
        return enlace;
    }

    private void darDeBaja(Administrator administradora, Actor quien, String ip) {
        Instant ahora = reloj.instant();
        boolean estabaActiva = administradora.activa();
        administradora.desactivar();
        administradoras.guardar(administradora);
        sesiones.revocarActivas(administradora.id(), ahora, RevokeReason.DEACTIVATED);
        enlaces.anularPendientes(administradora.id(), ahora);
        auditar(administradora, CoreAuditAction.ADMINISTRATOR_DEACTIVATED, quien, ip,
                Map.of("active", new Change(estabaActiva, false)));
    }

    /** Cada fila lleva primero de quién se trata (una copia del nombre: el acta no cambia si la renombran). */
    private void auditar(Administrator administradora, CoreAuditAction accion, Actor quien, String ip,
                         Map<String, Change> cambios) {
        Map<String, Change> conNombre = new LinkedHashMap<>();
        conNombre.put("administrator", Change.nuevo(administradora.nombre()));
        conNombre.putAll(cambios);
        auditoria.registrar(AuditEntry.nueva(administradora.companyId(), quien, accion, administradora.id(), null,
                conNombre, ip, reloj.instant()));
    }

    /** Bloquea las ADMIN activas de la empresa y exige que quede alguna además de esta. */
    private void exigirOtraAdmin(Long companyId, Long administratorId) {
        boolean quedaOtra = administradoras.adminsActivasParaCambiar(companyId).stream()
                .anyMatch(a -> !a.id().equals(administratorId));
        if (!quedaOtra) {
            throw new DomainException(CoreError.ULTIMO_ADMINISTRADOR);
        }
    }

    private static void exigirQueNoSeaElla(Actor quien, Long administratorId) {
        if (quien.esAdministradora(administratorId)) {
            throw new DomainException(CoreError.OPERACION_SOBRE_SI_MISMA);
        }
    }

    /** Una administradora de otra empresa se trata como inexistente. */
    private Administrator deLaEmpresa(Long companyId, Long administratorId) {
        return administradoras.porId(administratorId)
                .filter(a -> a.companyId().equals(companyId))
                .orElseThrow(() -> new DomainException(CoreError.ADMINISTRADOR_NO_ENCONTRADO));
    }

    private IssuedLink emitir(Long administratorId, Purpose proposito, Instant ahora) {
        enlaces.anularPendientes(administratorId, ahora);
        String token = secretos.nuevoSecretoAleatorio();
        AccessLink enlace = AccessLink.emitir(administratorId, secretos.huellaDeLlave(token), proposito, ahora,
                reglas.validezEnlace());
        enlaces.guardar(enlace);
        return new IssuedLink(reglas.enlaceDeAcceso(token), enlace.venceEn());
    }

    private Administrator buscar(Long id) {
        return administradoras.porId(id)
                .orElseThrow(() -> new DomainException(CoreError.ADMINISTRADOR_NO_ENCONTRADO));
    }
}
