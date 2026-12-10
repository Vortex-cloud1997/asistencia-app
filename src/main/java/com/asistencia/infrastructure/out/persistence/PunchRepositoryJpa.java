package com.asistencia.infrastructure.out.persistence;

import com.asistencia.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.application.port.out.PunchRepository;
import com.asistencia.domain.model.Punch;
import com.asistencia.domain.model.LastPunch;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class PunchRepositoryJpa implements PunchRepository, PanacheRepository<PunchEntity> {

    @Override
    public Punch guardar(Punch m) {
        PunchEntity entidad = new PunchEntity();
        entidad.companyId = m.companyId();
        entidad.empleadoId = m.empleadoId();
        entidad.equipoId = m.equipoId();
        entidad.tipo = m.tipo();
        entidad.fechaHora = m.fechaHora();
        entidad.ip = m.ip();
        entidad.foto = m.foto();
        persist(entidad);
        return new Punch(entidad.id, m.companyId(), m.empleadoId(), m.equipoId(), m.tipo(), m.fechaHora(), m.ip(), m.foto());
    }

    @Override
    public Optional<LastPunch> ultimaDe(Long empleadoId) {
        // Sin la foto. Usa el índice ix_marcacion_empleado_fecha.
        return getEntityManager().createQuery(
                        "select new com.asistencia.domain.model.LastPunch(m.tipo, m.fechaHora) "
                                + "from PunchEntity m where m.empleadoId = :empleadoId "
                                + "order by m.fechaHora desc", LastPunch.class)
                .setParameter("empleadoId", empleadoId)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
    }

    @Override
    public List<DailyRecord> registrosEntre(Long companyId, Instant desde, Instant hasta) {
        // join fetch: evita N+1
        return find("from PunchEntity m join fetch m.empleado "
                        + "where m.companyId = ?1 and m.fechaHora >= ?2 and m.fechaHora < ?3 order by m.fechaHora",
                companyId, desde, hasta)
                .list().stream()
                .map(m -> new DailyRecord(m.id, m.empleadoId, m.empleado.nombre,
                        EmployeeRepositoryJpa.aDominio(m.empleado).iniciales(), m.tipo, m.fechaHora))
                .toList();
    }
}
