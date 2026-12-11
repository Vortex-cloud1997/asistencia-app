package com.asistencia.mode.tablet.application.port.in;

import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.util.UUID;

public interface RecordPunchUseCase {

    PunchResult validar(PunchRequest solicitud);

    record PunchRequest(UUID token, String llaveEquipo, String ipEquipo, byte[] foto) {
    }

    record PunchResult(String nombre, String iniciales, String cargo,
                              PunchType tipo, Instant fechaHora) {
    }
}
