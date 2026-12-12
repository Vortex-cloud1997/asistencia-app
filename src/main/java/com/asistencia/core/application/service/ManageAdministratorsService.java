package com.asistencia.core.application.service;

import com.asistencia.core.application.AdminRules;
import com.asistencia.core.application.port.in.CompanyAdministratorsUseCase;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase;
import com.asistencia.core.application.port.out.AccessLinkRepository;
import com.asistencia.core.application.port.out.AdministratorRepository;
import com.asistencia.core.application.port.out.AdministratorSessionRepository;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AccessLink.Purpose;
import com.asistencia.core.domain.model.AccessLink;
import com.asistencia.core.domain.model.Administrator.Role;
import com.asistencia.core.domain.model.Administrator;
import com.asistencia.core.domain.model.AdministratorSession.RevokeReason;
import com.asistencia.core.domain.model.Company;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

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
    private final Clock reloj;

    public ManageAdministratorsService(CompanyRepository companies, AdministratorRepository administradoras,
                                       AdministratorSessionRepository sesiones, AccessLinkRepository enlaces,
                                       SecretProtector secretos, AdminRules reglas, Clock reloj) {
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
    public CreatedAdministrator crear(String codigoEmpresa, String nombre, String correo) {
        Company company = companies.byCode(codigoEmpresa)
                .orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
        return alta(company.id(), nombre, correo, Role.ADMIN);
    }

    @Override
    @Transactional
    public IssuedLink nuevoEnlace(Long administratorId) {
        return enlaceNuevo(buscar(administratorId));
    }

    @Override
    @Transactional
    public void desactivar(Long administratorId) {
        darDeBaja(buscar(administratorId));
    }

    // ---------- Panel (empresa de la sesión) ----------
    @Override
    public List<AdministratorSummary> listar(Long companyId) {
        return administradoras.deEmpresa(companyId).stream()
                .map(a -> new AdministratorSummary(a.id(), a.nombre(), a.correo(), a.rol().name(), a.activa(),
                        a.estaActivada()))
                .toList();
    }

    @Override
    @Transactional
    public CreatedAdministrator crear(Long companyId, String nombre, String correo, String rol) {
        return alta(companyId, nombre, correo, Role.desde(rol));
    }

    @Override
    @Transactional
    public void cambiarRol(Long companyId, Long actorId, Long administratorId, String rol) {
        Role nuevo = Role.desde(rol);
        Administrator administradora = deLaEmpresa(companyId, administratorId);
        exigirQueNoSeaElla(actorId, administratorId);
        if (administradora.esAdministradoraActiva() && nuevo != Role.ADMIN) {
            exigirOtraAdmin(companyId, administratorId);
        }
        administradora.cambiarRol(nuevo);
        administradoras.guardar(administradora);
    }

    @Override
    @Transactional
    public void desactivar(Long companyId, Long actorId, Long administratorId) {
        Administrator administradora = deLaEmpresa(companyId, administratorId);
        exigirQueNoSeaElla(actorId, administratorId);
        if (administradora.esAdministradoraActiva()) {
            exigirOtraAdmin(companyId, administratorId);
        }
        darDeBaja(administradora);
    }

    @Override
    @Transactional
    public IssuedLink nuevoEnlace(Long companyId, Long administratorId) {
        return enlaceNuevo(deLaEmpresa(companyId, administratorId));
    }

    // ---------- Comunes ----------
    private CreatedAdministrator alta(Long companyId, String nombre, String correo, Role rol) {
        Instant ahora = reloj.instant();
        Administrator nueva = Administrator.nueva(companyId, nombre, correo, rol, ahora);
        if (administradoras.porCorreo(nueva.correo()).isPresent()) {
            throw new DomainException(CoreError.CORREO_YA_REGISTRADO);
        }
        Administrator guardada = administradoras.guardar(nueva);
        IssuedLink enlace = emitir(guardada.id(), Purpose.ACTIVATE, ahora);
        return new CreatedAdministrator(guardada.id(), guardada.nombre(), guardada.correo(), enlace.link(),
                enlace.expiresAt());
    }

    private IssuedLink enlaceNuevo(Administrator administradora) {
        Purpose proposito = administradora.estaActivada() ? Purpose.RESET : Purpose.ACTIVATE;
        return emitir(administradora.id(), proposito, reloj.instant());
    }

    private void darDeBaja(Administrator administradora) {
        Instant ahora = reloj.instant();
        administradora.desactivar();
        administradoras.guardar(administradora);
        sesiones.revocarActivas(administradora.id(), ahora, RevokeReason.DEACTIVATED);
        enlaces.anularPendientes(administradora.id(), ahora);
    }

    /** Bloquea las ADMIN activas de la empresa y exige que quede alguna además de esta. */
    private void exigirOtraAdmin(Long companyId, Long administratorId) {
        boolean quedaOtra = administradoras.adminsActivasParaCambiar(companyId).stream()
                .anyMatch(a -> !a.id().equals(administratorId));
        if (!quedaOtra) {
            throw new DomainException(CoreError.ULTIMO_ADMINISTRADOR);
        }
    }

    private static void exigirQueNoSeaElla(Long actorId, Long administratorId) {
        if (actorId.equals(administratorId)) {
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
