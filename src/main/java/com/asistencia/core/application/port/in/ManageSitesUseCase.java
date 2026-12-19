package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.util.List;

/**
 * Sedes de la empresa (oficina sur, oficina este…), acotadas a la empresa de la administradora: una sede de
 * otra empresa responde igual que una inexistente.
 */
public interface ManageSitesUseCase {

    /** La principal primero, luego por nombre; incluye las desactivadas. */
    List<SiteSummary> listar(Long companyId);

    /** La ubicación es opcional (una sede que solo usa tablets no la necesita); si viene, completa. */
    SiteSummary crear(Long companyId, String nombre, Double latitud, Double longitud, Integer radioMetros,
                      Actor quien, String ip);

    /** Cambia nombre y ubicación. En el modo escritorio, la principal no puede quedar sin ubicación. */
    SiteSummary actualizar(Long companyId, Long siteId, String nombre, Double latitud, Double longitud,
                           Integer radioMetros, Actor quien, String ip);

    /** No se desactiva la principal ni una sede con empleados activos. */
    void desactivar(Long companyId, Long siteId, Actor quien, String ip);

    void reactivar(Long companyId, Long siteId, Actor quien, String ip);

    /** latitude, longitude y radiusM son null si la sede no tiene ubicación. */
    record SiteSummary(Long id, String name, Double latitude, Double longitude, Integer radiusM, boolean main,
                       boolean active) {
    }
}
