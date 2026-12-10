package com.asistencia.infraestructura.salida.persistencia;

import com.asistencia.aplicacion.puerto.salida.EquipoRepositorio;
import com.asistencia.dominio.modelo.Equipo;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class EquipoRepositorioJpa implements EquipoRepositorio, PanacheRepository<EquipoEntidad> {

    @Override
    public Optional<Equipo> porHuellaLlave(String huellaLlave) {
        return find("huellaLlave", huellaLlave).firstResultOptional().map(EquipoRepositorioJpa::aDominio);
    }

    @Override
    public Optional<Equipo> porId(Long id) {
        return findByIdOptional(id).map(EquipoRepositorioJpa::aDominio);
    }

    @Override
    public List<Equipo> deEmpresa(Long companyId) {
        return list("companyId = ?1 order by id", companyId).stream().map(EquipoRepositorioJpa::aDominio).toList();
    }

    @Override
    public List<Equipo> conLatidoDesde(Long companyId, Instant desde) {
        return list("companyId = ?1 and activo = true and ultimoLatido >= ?2", companyId, desde).stream()
                .map(EquipoRepositorioJpa::aDominio).toList();
    }

    @Override
    public Equipo guardar(Equipo equipo) {
        if (equipo.id() == null) {
            EquipoEntidad entidad = new EquipoEntidad();
            entidad.companyId = equipo.companyId();
            entidad.nombre = equipo.nombre();
            entidad.huellaLlave = equipo.huellaLlave();
            entidad.activo = equipo.activo();
            persist(entidad);
            return aDominio(entidad);
        }
        // Nombre, empresa y huella no cambian después del alta
        EquipoEntidad entidad = findById(equipo.id());
        entidad.ultimaIp = equipo.ultimaIp();
        entidad.ultimoLatido = equipo.ultimoLatido();
        entidad.activo = equipo.activo();
        return aDominio(entidad);
    }

    private static Equipo aDominio(EquipoEntidad e) {
        return new Equipo(e.id, e.companyId, e.nombre, e.huellaLlave, e.ultimaIp, e.ultimoLatido, e.activo);
    }
}
