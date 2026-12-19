package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.application.port.in.DailyReportUseCase.Location;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.PunchCorrection;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchLocation;
import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
        entidad.origen = m.origen();
        entidad.siteId = m.siteId();
        entidad.otraSede = m.otraSede();
        entidad.teletrabajo = m.teletrabajo();
        entidad.correccionId = m.correccionId();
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
                                + "from PunchEntity m where m.empleadoId = :empleadoId and m.anuladaPor is null "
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
                                + "s.nombre, m.otraSede, m.teletrabajo, "
                                + "case when m.datosBorradosEn is null then false else true end "
                                + "from PunchEntity m join m.empleado e "
                                + "left join OfficeSiteEntity s on s.id = m.siteId "
                                + "where m.companyId = :companyId and m.fechaHora >= :desde and m.fechaHora < :hasta "
                                + "and m.anuladaPor is null "
                                + "order by m.fechaHora", Object[].class)
                .setParameter("companyId", companyId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultStream()
                .map(PunchRepositoryJpa::aRegistro)
                .toList();
    }

    @Override
    public Optional<PunchRef> deLaEmpresa(Long companyId, Long marcacionId) {
        return getEntityManager().createQuery(
                        "select m.id, m.empleadoId, m.tipo, m.fechaHora, m.anuladaPor from PunchEntity m "
                                + "where m.id = :id and m.companyId = :companyId", Object[].class)
                .setParameter("id", marcacionId)
                .setParameter("companyId", companyId)
                .getResultStream()
                .findFirst()
                .map(f -> new PunchRef((Long) f[0], (Long) f[1], (PunchType) f[2], (Instant) f[3], f[4] != null));
    }

    @Override
    public List<CorrectablePunch> delEmpleadoEntre(Long empleadoId, Instant desde, Instant hasta) {
        // La corrección que importa: la que la anuló o, si no, la que la creó (manual)
        return getEntityManager().createQuery(
                        "select m.id, m.tipo, m.fechaHora, m.origen, case when m.foto is null then false else true end, "
                                + "m.anuladaPor, c.motivo, c.autocorreccion "
                                + "from PunchEntity m left join PunchCorrectionEntity c "
                                + "on c.id = coalesce(m.anuladaPor, m.correccionId) "
                                + "where m.empleadoId = :empleadoId and m.fechaHora >= :desde and m.fechaHora < :hasta "
                                + "order by m.fechaHora", Object[].class)
                .setParameter("empleadoId", empleadoId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultStream()
                .map(f -> new CorrectablePunch((Long) f[0], (PunchType) f[1], (Instant) f[2], (PunchOrigin) f[3],
                        (Boolean) f[4], f[5] != null, (PunchCorrection.Reason) f[6], Boolean.TRUE.equals(f[7])))
                .toList();
    }

    @Override
    public List<RawPunch> crudasEntre(Long companyId, Instant desde, Instant hasta, RawFilter filtro) {
        // Proyección: ni fotos ni coordenadas salen de aquí; de la ubicación, solo si existe
        StringBuilder jpql = new StringBuilder(
                "select m.id, m.empleadoId, e.codigo, e.nombre, m.tipo, m.fechaHora, m.origen, s.nombre, m.otraSede, "
                        // «Sin ubicación» solo si nunca la tuvo: si se borró por plazo, no cuenta como fuera de zona
                        + "m.teletrabajo, m.fueraDeZona, "
                        + "case when m.latitud is null and m.datosBorradosEn is null then true else false end, "
                        + "case when m.foto is null then false else true end, m.anuladaPor, c.motivo, "
                        + "c.autocorreccion, case when m.datosBorradosEn is null then false else true end "
                        + "from PunchEntity m join m.empleado e "
                        + "left join OfficeSiteEntity s on s.id = m.siteId "
                        + "left join PunchCorrectionEntity c on c.id = coalesce(m.anuladaPor, m.correccionId) "
                        + "where m.companyId = :companyId and m.fechaHora >= :desde and m.fechaHora < :hasta");
        if (filtro.empleadoId() != null) {
            jpql.append(" and m.empleadoId = :empleadoId");
        }
        if (filtro.sedeId() != null) {
            jpql.append(" and m.siteId = :sedeId");
        }
        if (!filtro.incluirAnuladas()) {
            jpql.append(" and m.anuladaPor is null");
        }
        jpql.append(" order by m.fechaHora, m.id");
        var consulta = getEntityManager().createQuery(jpql.toString(), Object[].class)
                .setParameter("companyId", companyId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta);
        if (filtro.empleadoId() != null) {
            consulta.setParameter("empleadoId", filtro.empleadoId());
        }
        if (filtro.sedeId() != null) {
            consulta.setParameter("sedeId", filtro.sedeId());
        }
        return consulta.getResultStream().map(PunchRepositoryJpa::aCruda).toList();
    }

    private static RawPunch aCruda(Object[] f) {
        PunchOrigin origen = (PunchOrigin) f[6];
        boolean delCelular = origen == PunchOrigin.DESK || origen == PunchOrigin.REMOTE;
        boolean fueraDeZona = delCelular && (Boolean.TRUE.equals(f[10]) || Boolean.TRUE.equals(f[11]));
        return new RawPunch((Long) f[0], (Long) f[1], (String) f[2], (String) f[3], (PunchType) f[4], (Instant) f[5],
                origen, (String) f[7], Boolean.TRUE.equals(f[8]), Boolean.TRUE.equals(f[9]), fueraDeZona,
                (Boolean) f[12], f[13] != null, (PunchCorrection.Reason) f[14], Boolean.TRUE.equals(f[15]),
                Boolean.TRUE.equals(f[16]));
    }

    @Override
    public boolean anular(Long marcacionId, Long correccionId) {
        return update("anuladaPor = ?1 where id = ?2 and anuladaPor is null", correccionId, marcacionId) == 1;
    }

    private static DailyRecord aRegistro(Object[] f) {
        PunchOrigin origen = (PunchOrigin) f[6];
        // Solo las del celular traen ubicación (la tablet y la manual, no)
        Location ubicacion = origen == PunchOrigin.DESK || origen == PunchOrigin.REMOTE
                ? new Location(decimal(f[7]), decimal(f[8]), (Integer) f[9], (Integer) f[10], (Boolean) f[11])
                : null;
        return new DailyRecord((Long) f[0], (Long) f[1], (String) f[2], Employee.inicialesDe((String) f[2]),
                (PunchType) f[3], (Instant) f[4], (Boolean) f[5], origen, ubicacion, (String) f[12], (Boolean) f[13],
                (Boolean) f[14], (Boolean) f[15]);
    }

    private static Double decimal(Object valor) {
        return valor == null ? null : ((BigDecimal) valor).doubleValue();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Long> empresasConDatosPorBorrar() {
        return ((List<Number>) getEntityManager().createNativeQuery(
                        "select distinct company_id from marcacion where " + CON_DATOS_POR_BORRAR)
                .getResultList()).stream().map(Number::longValue).toList();
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public int borrarFotosYUbicacion(Long companyId, Instant antesDe, Instant ahora, int lote) {
        // SKIP LOCKED: si otra réplica ya tomó esas filas, esta sigue con otras en vez de esperarla
        return getEntityManager().createNativeQuery(
                        "update marcacion set foto = null, latitud = null, longitud = null, precision_m = null, "
                                + "distancia_m = null, datos_borrados_en = :ahora "
                                + "where id in (select id from marcacion where company_id = :companyId "
                                + "and fecha_hora < :antesDe and " + CON_DATOS_POR_BORRAR
                                + " order by fecha_hora limit :lote for update skip locked)")
                .setParameter("ahora", ahora)
                .setParameter("companyId", companyId)
                .setParameter("antesDe", antesDe)
                .setParameter("lote", lote)
                .executeUpdate();
    }

    /** Las mismas condiciones que el índice parcial ix_marcacion_por_borrar (V25), para que la consulta lo use. */
    private static final String CON_DATOS_POR_BORRAR = "datos_borrados_en is null "
            + "and (foto is not null or latitud is not null or precision_m is not null or distancia_m is not null)";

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
