package com.asistencia.application.service;

import com.asistencia.application.port.in.PunchPhotoUseCase;
import com.asistencia.application.port.out.PunchRepository;
import com.asistencia.domain.exception.AttendanceException;
import com.asistencia.domain.exception.AttendanceException.Reason;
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
                .orElseThrow(() -> new AttendanceException(Reason.FOTO_NO_ENCONTRADA));
    }
}
