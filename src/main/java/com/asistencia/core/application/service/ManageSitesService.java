package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.ManageSitesUseCase;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class ManageSitesService implements ManageSitesUseCase {

    private final OfficeSiteRepository sedes;
    private final EmployeeRepository empleados;
    private final CompanyRepository companies;

    public ManageSitesService(OfficeSiteRepository sedes, EmployeeRepository empleados, CompanyRepository companies) {
        this.sedes = sedes;
        this.empleados = empleados;
        this.companies = companies;
    }

    @Override
    public List<SiteSummary> listar(Long companyId) {
        return sedes.deEmpresa(companyId).stream().map(ManageSitesService::aResumen).toList();
    }

    @Override
    @Transactional
    public SiteSummary crear(Long companyId, String nombre, Double latitud, Double longitud, Integer radioMetros) {
        OfficeSite nueva = OfficeSite.nueva(companyId, nombre, ubicacion(latitud, longitud, radioMetros));
        exigirNombreLibre(companyId, nueva.nombre(), null);
        return aResumen(sedes.guardar(nueva));
    }

    @Override
    @Transactional
    public SiteSummary actualizar(Long companyId, Long siteId, String nombre, Double latitud, Double longitud,
                                  Integer radioMetros) {
        OfficeSite actual = deLaEmpresa(companyId, siteId);
        OfficeLocation ubicacion = ubicacion(latitud, longitud, radioMetros);
        if (actual.principal() && ubicacion == null && enModoEscritorio(companyId)) {
            throw new DomainException(CoreError.SEDE_PRINCIPAL_SIN_UBICACION);
        }
        OfficeSite cambiada = new OfficeSite(actual.id(), companyId, nombre, ubicacion, actual.principal(), actual.activa());
        exigirNombreLibre(companyId, cambiada.nombre(), siteId);
        return aResumen(sedes.guardar(cambiada));
    }

    @Override
    @Transactional
    public void desactivar(Long companyId, Long siteId) {
        OfficeSite sede = deLaEmpresa(companyId, siteId);
        if (sede.principal()) {
            throw new DomainException(CoreError.SEDE_PRINCIPAL);
        }
        if (empleados.activosEnSede(siteId) > 0) {
            throw new DomainException(CoreError.SEDE_CON_EMPLEADOS);
        }
        sedes.guardar(new OfficeSite(sede.id(), companyId, sede.nombre(), sede.ubicacion(), false, false));
    }

    @Override
    @Transactional
    public void reactivar(Long companyId, Long siteId) {
        OfficeSite sede = deLaEmpresa(companyId, siteId);
        sedes.guardar(new OfficeSite(sede.id(), companyId, sede.nombre(), sede.ubicacion(), sede.principal(), true));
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
