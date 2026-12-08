package com.asistencia.dominio.modelo;

import java.time.Instant;

public record Marcacion(Long id, Long companyId, Long empleadoId, Long equipoId, TipoMarcacion tipo,
                        Instant fechaHora, String ip, byte[] foto) {
}
