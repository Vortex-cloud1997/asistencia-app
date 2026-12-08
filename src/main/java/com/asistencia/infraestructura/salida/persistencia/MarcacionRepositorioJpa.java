package com.asistencia.infraestructura.salida.persistencia;

import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso.RegistroDelDia;
import com.asistencia.aplicacion.puerto.salida.MarcacionRepositorio;
import com.asistencia.dominio.modelo.Marcacion;
import com.asistencia.dominio.modelo.UltimaMarcacion;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class MarcacionRepositorioJpa implements MarcacionRepositorio, PanacheRepository<MarcacionEntidad> {

    @Override
    public Marcacion guardar(Marcacion m) {
        MarcacionEntidad entidad = new MarcacionEntidad();
        entidad.companyId = m.companyId();
        entidad.empleadoId = m.empleadoId();
        entidad.equipoId = m.equipoId();
        entidad.tipo = m.tipo();
        entidad.fechaHora = m.fechaHora();
        entidad.ip = m.ip();
        entidad.foto = m.foto();
        persist(entidad);
        return new Marcacion(entidad.id, m.companyId(), m.empleadoId(), m.equipoId(), m.tipo(), m.fechaHora(), m.ip(), m.foto());
    }

    @Override
    public Optional<UltimaMarcacion> ultimaDe(Long empleadoId) {
        // Sin la foto. Usa el índice ix_marcacion_empleado_fecha.
        return getEntityManager().createQuery(
                        "select new com.asistencia.dominio.modelo.UltimaMarcacion(m.tipo, m.fechaHora) "
                                + "from MarcacionEntidad m where m.empleadoId = :empleadoId "
                                + "order by m.fechaHora desc", UltimaMarcacion.class)
                .setParameter("empleadoId", empleadoId)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
    }

    @Override
    public List<RegistroDelDia> registrosEntre(Long companyId, Instant desde, Instant hasta) {
        // join fetch: evita N+1
        return find("from MarcacionEntidad m join fetch m.empleado "
                        + "where m.companyId = ?1 and m.fechaHora >= ?2 and m.fechaHora < ?3 order by m.fechaHora",
                companyId, desde, hasta)
                .list().stream()
                .map(m -> new RegistroDelDia(m.id, m.empleadoId, m.empleado.nombre,
                        EmpleadoRepositorioJpa.aDominio(m.empleado).iniciales(), m.tipo, m.fechaHora))
                .toList();
    }
}
