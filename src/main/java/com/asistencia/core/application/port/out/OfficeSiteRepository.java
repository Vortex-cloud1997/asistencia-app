package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.OfficeSite;

import java.util.List;
import java.util.Optional;

public interface OfficeSiteRepository {

    /** Todas las sedes de la empresa (activas e inactivas), la principal primero y luego por nombre. */
    List<OfficeSite> deEmpresa(Long companyId);

    Optional<OfficeSite> principalDe(Long companyId);

    /** La sede, solo si es de esa empresa. */
    Optional<OfficeSite> deLaEmpresa(Long companyId, Long siteId);

    /** Inserta si no tiene id; si lo tiene, actualiza nombre, ubicación y estado. */
    OfficeSite guardar(OfficeSite sede);
}
