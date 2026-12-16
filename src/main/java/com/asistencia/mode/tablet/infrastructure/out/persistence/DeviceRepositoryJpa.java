package com.asistencia.mode.tablet.infrastructure.out.persistence;

import com.asistencia.mode.tablet.application.port.out.DeviceRepository;
import com.asistencia.mode.tablet.domain.model.Device;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class DeviceRepositoryJpa implements DeviceRepository, PanacheRepository<DeviceEntity> {

    @Override
    public Optional<Device> porHuellaLlave(String huellaLlave) {
        return find("huellaLlave", huellaLlave).firstResultOptional().map(DeviceRepositoryJpa::aDominio);
    }

    @Override
    public Optional<Device> porId(Long id) {
        return findByIdOptional(id).map(DeviceRepositoryJpa::aDominio);
    }

    @Override
    public List<Device> deEmpresa(Long companyId) {
        return list("companyId = ?1 order by id", companyId).stream().map(DeviceRepositoryJpa::aDominio).toList();
    }

    @Override
    public List<Device> conLatidoDesde(Long companyId, Instant desde) {
        return list("companyId = ?1 and activo = true and ultimoLatido >= ?2", companyId, desde).stream()
                .map(DeviceRepositoryJpa::aDominio).toList();
    }

    @Override
    public Device guardar(Device equipo) {
        if (equipo.id() == null) {
            DeviceEntity entidad = new DeviceEntity();
            entidad.companyId = equipo.companyId();
            entidad.siteId = equipo.siteId();
            entidad.nombre = equipo.nombre();
            entidad.huellaLlave = equipo.huellaLlave();
            entidad.activo = equipo.activo();
            persist(entidad);
            return aDominio(entidad);
        }
        // Nombre, empresa y huella no cambian después del alta
        DeviceEntity entidad = findById(equipo.id());
        entidad.ultimaIp = equipo.ultimaIp();
        entidad.ultimoLatido = equipo.ultimoLatido();
        entidad.activo = equipo.activo();
        return aDominio(entidad);
    }

    private static Device aDominio(DeviceEntity e) {
        return new Device(e.id, e.companyId, e.siteId, e.nombre, e.huellaLlave, e.ultimaIp, e.ultimoLatido, e.activo);
    }
}
