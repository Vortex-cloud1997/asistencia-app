package com.asistencia.core.application.port.in;

/** Foto de una marcación para el panel. Una de otra empresa responde igual que una inexistente. */
public interface PunchPhotoUseCase {

    byte[] foto(Long companyId, Long marcacionId);
}
