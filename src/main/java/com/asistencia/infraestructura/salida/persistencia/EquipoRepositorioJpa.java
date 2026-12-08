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
    public List<Equipo> conLatidoDesde(Long companyId, Instant desde) {
        return list("companyId = ?1 and ultimoLatido >= ?2", companyId, desde).stream().map(EquipoRepositorioJpa::aDominio).toList();
    }

    @Override
    public void guardar(Equipo equipo) {
        // Solo actualiza el latido; los equipos se dan de alta aparte.
        EquipoEntidad entidad = findById(equipo.id());
        entidad.ultimaIp = equipo.ultimaIp();
        entidad.ultimoLatido = equipo.ultimoLatido();
    }

    private static Equipo aDominio(EquipoEntidad e) {
        return new Equipo(e.id, e.companyId, e.nombre, e.huellaLlave, e.ultimaIp, e.ultimoLatido);
    }
}
