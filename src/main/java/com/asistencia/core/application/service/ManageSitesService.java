package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.ManageSitesUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@ApplicationScoped
public class ManageSitesService implements ManageSitesUseCase {

    private final OfficeSiteRepository sedes;
    private final EmployeeRepository empleados;
    private final CompanyRepository companies;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageSitesService(OfficeSiteRepository sedes, EmployeeRepository empleados, CompanyRepository companies,
                              AuditLog auditoria, Clock reloj) {
        this.sedes = sedes;
        this.empleados = empleados;
        this.companies = companies;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public List<SiteSummary> listar(Long companyId) {
        return sedes.deEmpresa(companyId).stream().map(ManageSitesService::aResumen).toList();
    }

    @Override
    @Transactional
    public SiteSummary crear(Long companyId, String nombre, Double latitud, Double longitud, Integer radioMetros,
                             Actor quien, String ip) {
        OfficeSite nueva = OfficeSite.nueva(companyId, nombre, ubicacion(latitud, longitud, radioMetros));
        exigirNombreLibre(companyId, nueva.nombre(), null);
        OfficeSite guardada = sedes.guardar(nueva);
        auditar(companyId, quien, ip, CoreAuditAction.SITE_CREATED, guardada.id(), diferencias(null, guardada));
        return aResumen(guardada);
    }

    @Override
    @Transactional
    public SiteSummary actualizar(Long companyId, Long siteId, String nombre, Double latitud, Double longitud,
                                  Integer radioMetros, Actor quien, String ip) {
        OfficeSite actual = deLaEmpresa(companyId, siteId);
        OfficeLocation ubicacion = ubicacion(latitud, longitud, radioMetros);
        if (actual.principal() && ubicacion == null && enModoEscritorio(companyId)) {
            throw new DomainException(CoreError.SEDE_PRINCIPAL_SIN_UBICACION);
        }
        OfficeSite cambiada = new OfficeSite(actual.id(), companyId, nombre, ubicacion, actual.principal(), actual.activa());
        exigirNombreLibre(companyId, cambiada.nombre(), siteId);
        Map<String, Change> cambios = diferencias(actual, cambiada);
        if (cambios.isEmpty()) {
            return aResumen(actual);   // nada que guardar ni que auditar
        }
        OfficeSite guardada = sedes.guardar(cambiada);
        auditar(companyId, quien, ip, CoreAuditAction.SITE_UPDATED, guardada.id(), conNombre(guardada, cambios));
        return aResumen(guardada);
    }

    @Override
    @Transactional
    public void desactivar(Long companyId, Long siteId, Actor quien, String ip) {
        OfficeSite sede = deLaEmpresa(companyId, siteId);
        if (sede.principal()) {
            throw new DomainException(CoreError.SEDE_PRINCIPAL);
        }
        if (empleados.activosEnSede(siteId) > 0) {
            throw new DomainException(CoreError.SEDE_CON_EMPLEADOS);
        }
        sedes.guardar(new OfficeSite(sede.id(), companyId, sede.nombre(), sede.ubicacion(), false, false));
        auditar(companyId, quien, ip, CoreAuditAction.SITE_DEACTIVATED, sede.id(),
                conNombre(sede, Map.of("active", new Change(sede.activa(), false))));
    }

    @Override
    @Transactional
    public void reactivar(Long companyId, Long siteId, Actor quien, String ip) {
        OfficeSite sede = deLaEmpresa(companyId, siteId);
        sedes.guardar(new OfficeSite(sede.id(), companyId, sede.nombre(), sede.ubicacion(), sede.principal(), true));
        auditar(companyId, quien, ip, CoreAuditAction.SITE_REACTIVATED, sede.id(),
                conNombre(sede, Map.of("active", new Change(sede.activa(), true))));
    }

    private void auditar(Long companyId, Actor quien, String ip, CoreAuditAction accion, Long siteId,
                         Map<String, Change> cambios) {
        auditoria.registrar(AuditEntry.nueva(companyId, quien, accion, siteId, null, cambios, ip, reloj.instant()));
    }

    /** Nombre, ubicación y radio que cambiaron; con {@code antes} null, todos (un alta). */
    private static Map<String, Change> diferencias(OfficeSite antes, OfficeSite despues) {
        Map<String, Change> cambios = new LinkedHashMap<>();
        anotar(cambios, "name", antes == null ? null : antes.nombre(), despues.nombre());
        OfficeLocation a = antes == null ? null : antes.ubicacion();
        OfficeLocation d = despues.ubicacion();
        anotar(cambios, "latitude", a == null ? null : a.latitud(), d == null ? null : d.latitud());
        anotar(cambios, "longitude", a == null ? null : a.longitud(), d == null ? null : d.longitud());
        anotar(cambios, "radiusM", a == null ? null : a.radioMetros(), d == null ? null : d.radioMetros());
        return cambios;
    }

    private static void anotar(Map<String, Change> cambios, String campo, Object antes, Object despues) {
        if (!Objects.equals(antes, despues)) {
            cambios.put(campo, new Change(antes, despues));
        }
    }

    /** Si el nombre no cambió, igual se anota de qué sede se trata. */
    private static Map<String, Change> conNombre(OfficeSite sede, Map<String, Change> cambios) {
        Map<String, Change> conSede = new LinkedHashMap<>();
        if (!cambios.containsKey("name")) {
            conSede.put("site", Change.nuevo(sede.nombre()));
        }
        conSede.putAll(cambios);
        return conSede;
    }

    private OfficeSite deLaEmpresa(Long companyId, Long siteId) {
        return sedes.deLaEmpresa(companyId, siteId).orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
    }

    private void exigirNombreLibre(Long companyId, String nombre, Long salvoSede) {
        boolean ocupado = sedes.deEmpresa(companyId).stream()
                .anyMatch(s -> s.nombre().equalsIgnoreCase(nombre) && !s.id().equals(salvoSede));
        if (ocupado) {
            throw new DomainException(CoreError.SEDE_YA_EXISTE);
        }
    }

    private boolean enModoEscritorio(Long companyId) {
        return companies.byId(companyId).map(c -> c.punchMode() == PunchMode.DESK).orElse(false);
    }

    /** Las tres o ninguna. */
    private static OfficeLocation ubicacion(Double latitud, Double longitud, Integer radioMetros) {
        if (latitud == null && longitud == null && radioMetros == null) {
            return null;
        }
        if (latitud == null || longitud == null || radioMetros == null) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        return new OfficeLocation(latitud, longitud, radioMetros);   // valida los rangos
    }

    private static SiteSummary aResumen(OfficeSite s) {
        OfficeLocation u = s.ubicacion();
        return u == null
                ? new SiteSummary(s.id(), s.nombre(), null, null, null, s.principal(), s.activa())
                : new SiteSummary(s.id(), s.nombre(), u.latitud(), u.longitud(), u.radioMetros(), s.principal(), s.activa());
    }
}
