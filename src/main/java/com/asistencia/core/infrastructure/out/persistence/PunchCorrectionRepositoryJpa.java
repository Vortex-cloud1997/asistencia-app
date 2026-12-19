package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.PunchCorrectionRepository;
import com.asistencia.core.domain.model.PunchCorrection;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PunchCorrectionRepositoryJpa implements PunchCorrectionRepository,
        PanacheRepository<PunchCorrectionEntity> {

    @Override
    public PunchCorrection guardar(PunchCorrection c) {
        if (c.id() != null) {
            PunchCorrectionEntity e = findById(c.id());
            e.marcacionId = c.marcacionId();   // lo único que cambia: la marca manual que creó
            return aDominio(e);
        }
        PunchCorrectionEntity e = new PunchCorrectionEntity();
        e.companyId = c.companyId();
        e.employeeId = c.employeeId();
        e.accion = c.accion();
        e.marcacionId = c.marcacionId();
        e.tipo = c.tipo();
        e.fechaHora = c.fechaHora();
        e.motivo = c.motivo();
        e.nota = c.nota();
        e.estado = c.estado();
        e.origen = c.origen();
        e.registradoPor = c.registradoPor();
        e.aprobadoPor = c.aprobadoPor();
        e.aprobadoEn = c.aprobadoEn();
        e.autocorreccion = c.autocorreccion();
        e.creadoEn = c.creadoEn();
        persist(e);
        return aDominio(e);
    }

    private static PunchCorrection aDominio(PunchCorrectionEntity e) {
        return new PunchCorrection(e.id, e.companyId, e.employeeId, e.accion, e.marcacionId, e.tipo, e.fechaHora,
                e.motivo, e.nota, e.estado, e.origen, e.registradoPor, e.aprobadoPor, e.aprobadoEn, e.autocorreccion,
                e.creadoEn);
    }
}
