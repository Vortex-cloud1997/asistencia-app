package com.asistencia.dominio.modelo;

import java.time.Instant;

/** Un registro de entrada o salida, con la foto que tomó la tablet como respaldo. */
public record Marcacion(Long id, Long empleadoId, Long equipoId, TipoMarcacion tipo,
                        Instant fechaHora, String ip, byte[] foto) {
}
