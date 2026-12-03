package com.asistencia.infraestructura.salida.persistencia;

import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import com.asistencia.aplicacion.puerto.salida.MarcacionRepositorio;
import com.asistencia.dominio.modelo.Marcacion;
import com.asistencia.dominio.modelo.TipoMarcacion;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class MarcacionRepositorioJpa implements MarcacionRepositorio, PanacheRepository<MarcacionEntidad> {

    @Override
    public Marcacion guardar(Marcacion m) {
        MarcacionEntidad entidad = new MarcacionEntidad();
        entidad.empleadoId = m.empleadoId();
        entidad.equipoId = m.equipoId();
        entidad.tipo = m.tipo();
        entidad.fechaHora = m.fechaHora();
        entidad.ip = m.ip();
        entidad.foto = m.foto();
        persist(entidad);
        return new Marcacion(entidad.id, m.empleadoId(), m.equipoId(), m.tipo(), m.fechaHora(), m.ip(), m.foto());
    }

    @Override
    public Optional<TipoMarcacion> ultimoTipoEntre(Long empleadoId, Instant desde, Instant hasta) {
        return find("empleadoId = ?1 and fechaHora >= ?2 and fechaHora < ?3",
                Sort.descending("fechaHora"), empleadoId, desde, hasta)
                .firstResultOptional()
                .map(m -> m.tipo);
    }

    @Override
    public List<RegistroDelDia> registrosEntre(Instant desde, Instant hasta) {
        // "join fetch" trae el empleado en la misma consulta: evita una consulta extra por fila (N+1)
        return find("from MarcacionEntidad m join fetch m.empleado "
                        + "where m.fechaHora >= ?1 and m.fechaHora < ?2 order by m.fechaHora",
                desde, hasta)
                .list().stream()
                .map(m -> new RegistroDelDia(m.id, m.empleado.nombre,
                        EmpleadoRepositorioJpa.aDominio(m.empleado).iniciales(), m.tipo, m.fechaHora))
                .toList();
    }
}
