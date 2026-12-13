package com.asistencia.core.domain.model;

import java.time.Instant;

/**
 * Una marcación. La de la tablet trae el equipo y no la ubicación; la del modo escritorio, al revés.
 *
 * @param equipoId  la tablet que validó (null si {@code origen} es DESK)
 * @param ubicacion dónde estaba el celular (null si {@code origen} es TABLET)
 */
public record Punch(Long id, Long companyId, Long empleadoId, Long equipoId, PunchType tipo,
                    Instant fechaHora, String ip, byte[] foto, PunchOrigin origen, PunchLocation ubicacion) {

    public static Punch deTablet(Long companyId, Long empleadoId, Long equipoId, PunchType tipo, Instant fechaHora,
                                 String ip, byte[] foto) {
        return new Punch(null, companyId, empleadoId, equipoId, tipo, fechaHora, ip, foto, PunchOrigin.TABLET, null);
    }

    public static Punch deEscritorio(Long companyId, Long empleadoId, PunchType tipo, Instant fechaHora, String ip,
                                     byte[] foto, PunchLocation ubicacion) {
        return new Punch(null, companyId, empleadoId, null, tipo, fechaHora, ip, foto, PunchOrigin.DESK, ubicacion);
    }

    public Punch conId(Long nuevoId) {
        return new Punch(nuevoId, companyId, empleadoId, equipoId, tipo, fechaHora, ip, foto, origen, ubicacion);
    }
}
