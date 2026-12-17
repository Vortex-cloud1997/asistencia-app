package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.application.port.in.DailyReportUseCase.Location;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchLocation;
import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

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
        entidad.origen = m.origen();
        entidad.siteId = m.siteId();
        entidad.otraSede = m.otraSede();
        entidad.teletrabajo = m.teletrabajo();
        PunchLocation ubicacion = m.ubicacion();
        if (ubicacion != null) {
            entidad.latitud = coordenada(ubicacion.latitud());
            entidad.longitud = coordenada(ubicacion.longitud());
            entidad.precisionM = ubicacion.precisionM();
            entidad.distanciaM = ubicacion.distanciaM();
            entidad.fueraDeZona = ubicacion.fueraDeZona();
        }
        persist(entidad);
        return m.conId(entidad.id);
    }

    @Override
    public Optional<LastPunch> ultimaDe(Long empleadoId) {
        // Sin la foto. Usa el índice ix_marcacion_empleado_fecha.
        return getEntityManager().createQuery(
                        "select new com.asistencia.core.domain.model.LastPunch(m.tipo, m.fechaHora) "
                                + "from PunchEntity m where m.empleadoId = :empleadoId "
                                + "order by m.fechaHora desc", LastPunch.class)
                .setParameter("empleadoId", empleadoId)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
    }

    @Override
    public List<DailyRecord> registrosEntre(Long companyId, Instant desde, Instant hasta) {
        // Proyección: nunca lee los bytes de las fotos (≈30 KB cada una), solo si existen
        return getEntityManager().createQuery(
                        "select m.id, m.empleadoId, e.nombre, m.tipo, m.fechaHora, "
                                + "case when m.foto is null then false else true end, "
                                + "m.origen, m.latitud, m.longitud, m.precisionM, m.distanciaM, m.fueraDeZona, "
                                + "s.nombre, m.otraSede, m.teletrabajo "
                                + "from PunchEntity m join m.empleado e "
                                + "left join OfficeSiteEntity s on s.id = m.siteId "
                                + "where m.companyId = :companyId and m.fechaHora >= :desde and m.fechaHora < :hasta "
                                + "order by m.fechaHora", Object[].class)
                .setParameter("companyId", companyId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultStream()
                .map(PunchRepositoryJpa::aRegistro)
                .toList();
    }

    @Override
    public Map<Long, Instant> primerasMarcaciones(Long companyId) {
        return getEntityManager().createQuery(
                        "select m.empleadoId, min(m.fechaHora) from PunchEntity m "
                                + "where m.companyId = :companyId group by m.empleadoId", Object[].class)
                .setParameter("companyId", companyId)
                .getResultStream()
                .collect(Collectors.toMap(f -> (Long) f[0], f -> (Instant) f[1]));
    }

    private static DailyRecord aRegistro(Object[] f) {
        PunchOrigin origen = (PunchOrigin) f[6];
        Location ubicacion = origen != PunchOrigin.TABLET
                ? new Location(decimal(f[7]), decimal(f[8]), (Integer) f[9], (Integer) f[10], (Boolean) f[11])
                : null;
        return new DailyRecord((Long) f[0], (Long) f[1], (String) f[2], Employee.inicialesDe((String) f[2]),
                (PunchType) f[3], (Instant) f[4], (Boolean) f[5], origen, ubicacion, (String) f[12], (Boolean) f[13],
                (Boolean) f[14]);
    }

    private static Double decimal(Object valor) {
        return valor == null ? null : ((BigDecimal) valor).doubleValue();
    }

    @Override
    public Optional<byte[]> fotoDe(Long marcacionId, Long companyId) {
        return getEntityManager().createQuery(
                        "select m.foto from PunchEntity m where m.id = :id and m.companyId = :companyId", byte[].class)
                .setParameter("id", marcacionId)
                .setParameter("companyId", companyId)
                .getResultStream()
                .filter(foto -> foto != null)
                .findFirst();
    }

    /** Seis decimales (~11 cm), como la columna. */
    private static BigDecimal coordenada(Double valor) {
        return valor == null ? null : BigDecimal.valueOf(valor).setScale(6, RoundingMode.HALF_UP);
    }
}
