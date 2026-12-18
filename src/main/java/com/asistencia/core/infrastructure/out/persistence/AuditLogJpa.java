package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class AuditLogJpa implements AuditLog, PanacheRepository<AuditEntryEntity> {

    private static final String ANTES = "antes";
    private static final String DESPUES = "despues";

    @Override
    public void registrar(AuditEntry entrada) {
        AuditEntryEntity e = new AuditEntryEntity();
        e.companyId = entrada.companyId();
        e.actorType = entrada.actor().tipo();
        e.actorId = entrada.actor().id();
        e.actorName = entrada.actor().nombre();
        e.accion = entrada.accion();
        e.entidad = entrada.entidad();
        e.entidadId = entrada.entidadId();
        e.employeeId = entrada.employeeId();
        e.cambios = new LinkedHashMap<>();
        entrada.cambios().forEach((campo, c) -> {
            Map<String, Object> valor = new HashMap<>();   // HashMap: admite null (un campo que no tenía valor)
            valor.put(ANTES, c.antes());
            valor.put(DESPUES, c.despues());
            e.cambios.put(campo, valor);
        });
        e.ip = entrada.ip();
        e.creadoEn = entrada.creadoEn();
        persist(e);
    }

    @Override
    public List<AuditEntry> deEmpresa(Long companyId, Filtro filtro, int pagina, int tamano) {
        StringBuilder consulta = new StringBuilder("companyId = :empresa");
        Parameters parametros = Parameters.with("empresa", companyId);
        if (filtro.accion() != null) {
            consulta.append(" and accion = :accion");
            parametros.and("accion", filtro.accion());
        }
        if (filtro.employeeId() != null) {
            consulta.append(" and employeeId = :empleado");
            parametros.and("empleado", filtro.employeeId());
        }
        if (filtro.desde() != null) {
            consulta.append(" and creadoEn >= :desde");
            parametros.and("desde", filtro.desde());
        }
        if (filtro.hasta() != null) {
            consulta.append(" and creadoEn < :hasta");
            parametros.and("hasta", filtro.hasta());
        }
        return find(consulta.toString(), Sort.descending("creadoEn", "id"), parametros)
                .page(Page.of(pagina, tamano))
                .list().stream()
                .map(AuditLogJpa::aDominio)
                .toList();
    }

    private static AuditEntry aDominio(AuditEntryEntity e) {
        Map<String, Change> cambios = new LinkedHashMap<>();
        e.cambios.forEach((campo, valor) -> cambios.put(campo, new Change(valor.get(ANTES), valor.get(DESPUES))));
        return new AuditEntry(e.id, e.companyId, new Actor(e.actorType, e.actorId, e.actorName), e.accion,
                e.entidad, e.entidadId, e.employeeId, cambios, e.ip, e.creadoEn);
    }
}
