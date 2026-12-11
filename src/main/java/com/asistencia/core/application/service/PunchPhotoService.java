package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.PunchPhotoUseCase;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PunchPhotoService implements PunchPhotoUseCase {

    private final PunchRepository marcaciones;

    public PunchPhotoService(PunchRepository marcaciones) {
        this.marcaciones = marcaciones;
    }

    @Override
    public byte[] foto(Long companyId, Long marcacionId) {
        return marcaciones.fotoDe(marcacionId, companyId)
                .orElseThrow(() -> new DomainException(CoreError.FOTO_NO_ENCONTRADA));
    }
}
