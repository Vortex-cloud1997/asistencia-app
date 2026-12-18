package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.time.LocalDate;
import java.util.List;

/**
 * Teletrabajo por fechas (solo la ADMIN: es una decisión de RR. HH.). Acotado a la empresa de la sesión: un
 * empleado o período de otra empresa responde igual que uno inexistente.
 */
public interface ManageRemoteWorkUseCase {

    /** Los períodos del empleado que todavía no terminaron (incluido el de hoy), por fecha. */
    List<RemoteWorkSummary> listar(Long companyId, Long employeeId);

    /** No se cruza con otro período suyo, no termina antes de hoy y dura como máximo un año. */
    RemoteWorkSummary agregar(Long companyId, Long employeeId, LocalDate desde, LocalDate hasta, Actor quien,
                              String ip);

    /** Quitar el de hoy termina su teletrabajo desde ya. */
    void quitar(Long companyId, Long periodId, Actor quien, String ip);

    record RemoteWorkSummary(Long id, LocalDate from, LocalDate to) {
    }
}
