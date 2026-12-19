package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.PunchCorrection;

/** Las correcciones de marcaciones (cada una con su motivo y quién la hizo). */
public interface PunchCorrectionRepository {

    /** Inserta una nueva o guarda la marca manual que creó. */
    PunchCorrection guardar(PunchCorrection correccion);
}
