package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.OfficeSite;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class OfficeSiteRepositoryJpa implements OfficeSiteRepository, PanacheRepository<OfficeSiteEntity> {

    @Override
    public List<OfficeSite> deEmpresa(Long companyId) {
        return list("companyId = ?1 order by principal desc, nombre", companyId).stream()
                .map(OfficeSiteRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public Optional<OfficeSite> principalDe(Long companyId) {
        return find("companyId = ?1 and principal = true", companyId).firstResultOptional()
                .map(OfficeSiteRepositoryJpa::aDominio);
    }

    @Override
    public Optional<OfficeSite> deLaEmpresa(Long companyId, Long siteId) {
        return find("id = ?1 and companyId = ?2", siteId, companyId).firstResultOptional()
                .map(OfficeSiteRepositoryJpa::aDominio);
    }

    @Override
    public OfficeSite guardar(OfficeSite sede) {
        OfficeSiteEntity entidad = sede.id() == null ? new OfficeSiteEntity() : findById(sede.id());
        if (sede.id() == null) {
            entidad.companyId = sede.companyId();
            entidad.principal = sede.principal();
        }
        entidad.nombre = sede.nombre();
        entidad.activa = sede.activa();
        OfficeLocation ubicacion = sede.ubicacion();
        entidad.latitud = ubicacion == null ? null : coordenada(ubicacion.latitud());
        entidad.longitud = ubicacion == null ? null : coordenada(ubicacion.longitud());
        entidad.radioM = ubicacion == null ? null : ubicacion.radioMetros();
        if (sede.id() == null) {
            persist(entidad);
        }
        return aDominio(entidad);
    }

    private static BigDecimal coordenada(double valor) {
        return BigDecimal.valueOf(valor).setScale(6, RoundingMode.HALF_UP);
    }

    static OfficeSite aDominio(OfficeSiteEntity e) {
        OfficeLocation ubicacion = e.latitud == null
                ? null
                : new OfficeLocation(e.latitud.doubleValue(), e.longitud.doubleValue(), e.radioM);
        return new OfficeSite(e.id, e.companyId, e.nombre, ubicacion, e.principal, e.activa);
    }
}
