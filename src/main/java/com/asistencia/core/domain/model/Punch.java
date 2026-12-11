package com.asistencia.core.domain.model;

import java.time.Instant;

public record Punch(Long id, Long companyId, Long empleadoId, Long equipoId, PunchType tipo,
                        Instant fechaHora, String ip, byte[] foto) {
}
