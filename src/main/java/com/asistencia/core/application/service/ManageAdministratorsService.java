package com.asistencia.core.application.service;

import com.asistencia.core.application.AdminRules;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase;
import com.asistencia.core.application.port.out.AccessLinkRepository;
import com.asistencia.core.application.port.out.AdministratorRepository;
import com.asistencia.core.application.port.out.AdministratorSessionRepository;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import com.asistencia.core.domain.model.AccessLink;
import com.asistencia.core.domain.model.AccessLink.Purpose;
import com.asistencia.core.domain.model.Administrator;
import com.asistencia.core.domain.model.AdministratorSession.RevokeReason;
import com.asistencia.core.domain.model.Company;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;

@ApplicationScoped
public class ManageAdministratorsService implements ManageAdministratorsUseCase {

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

    @Override
    @Transactional
    public CreatedAdministrator crear(String codigoEmpresa, String nombre, String correo) {
        Instant ahora = reloj.instant();
        Company company = companies.byCode(codigoEmpresa)
                .orElseThrow(() -> new AttendanceException(Reason.EMPRESA_NO_ENCONTRADA));
        Administrator nueva = Administrator.nueva(company.id(), nombre, correo, ahora);
        if (administradoras.porCorreo(nueva.correo()).isPresent()) {
            throw new AttendanceException(Reason.CORREO_YA_REGISTRADO);
        }
        Administrator guardada = administradoras.guardar(nueva);
        IssuedLink enlace = emitir(guardada.id(), Purpose.ACTIVATE, ahora);
        return new CreatedAdministrator(guardada.id(), guardada.nombre(), guardada.correo(), enlace.link(),
                enlace.expiresAt());
    }

    @Override
    @Transactional
    public IssuedLink nuevoEnlace(Long administratorId) {
        Administrator administradora = buscar(administratorId);
        Purpose proposito = administradora.estaActivada() ? Purpose.RESET : Purpose.ACTIVATE;
        return emitir(administradora.id(), proposito, reloj.instant());
    }

    @Override
    @Transactional
    public void desactivar(Long administratorId) {
        Instant ahora = reloj.instant();
        Administrator administradora = buscar(administratorId);
        administradora.desactivar();
        administradoras.guardar(administradora);
        sesiones.revocarActivas(administradora.id(), ahora, RevokeReason.DEACTIVATED);
        enlaces.anularPendientes(administradora.id(), ahora);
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
                .orElseThrow(() -> new AttendanceException(Reason.ADMINISTRADOR_NO_ENCONTRADO));
    }
}
