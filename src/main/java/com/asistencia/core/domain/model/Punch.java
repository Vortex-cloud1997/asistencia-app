package com.asistencia.core.domain.model;

import java.time.Instant;

/**
 * Una marcación. La de la tablet trae el equipo y no la ubicación; la del modo escritorio, al revés.
 *
 * @param equipoId  la tablet que validó (null si {@code origen} es DESK)
 * @param ubicacion dónde estaba el celular (null si {@code origen} es TABLET)
 * @param siteId    la sede donde se marcó (la de la tablet, o la del radio donde cayó el celular); null si fue
 *                  fuera de zona
 * @param otraSede  true si esa sede no es la del empleado (se registra igual, para que la administradora lo vea)
 * @param teletrabajo marcó fuera de las sedes en un día de teletrabajo (no cuenta como «fuera de zona»)
 * @param correccionId la corrección que la creó (solo las de origen MANUAL)
 */
public record Punch(Long id, Long companyId, Long empleadoId, Long equipoId, PunchType tipo,
                    Instant fechaHora, String ip, byte[] foto, PunchOrigin origen, PunchLocation ubicacion,
                    Long siteId, boolean otraSede, boolean teletrabajo, Long correccionId) {

    public static Punch deTablet(Long companyId, Long empleadoId, Long equipoId, PunchType tipo, Instant fechaHora,
                                 String ip, byte[] foto, Long siteId, boolean otraSede) {
        return new Punch(null, companyId, empleadoId, equipoId, tipo, fechaHora, ip, foto, PunchOrigin.TABLET, null,
                siteId, otraSede, false, null);
    }

    public static Punch deEscritorio(Long companyId, Long empleadoId, PunchType tipo, Instant fechaHora, String ip,
                                     byte[] foto, PunchLocation ubicacion, Long siteId, boolean otraSede,
                                     boolean teletrabajo) {
        return new Punch(null, companyId, empleadoId, null, tipo, fechaHora, ip, foto, PunchOrigin.DESK, ubicacion,
                siteId, otraSede, teletrabajo, null);
    }

    /**
     * Desde la app, sin QR: solo en un día de teletrabajo de quien marca con tablet. Si cayó en una sede (siteId) cuenta
     * como marcación en esa sede; si no, es teletrabajo.
     */
    public static Punch desdeCasa(Long companyId, Long empleadoId, PunchType tipo, Instant fechaHora, String ip,
                                  byte[] foto, PunchLocation ubicacion, Long siteId, boolean otraSede) {
        return new Punch(null, companyId, empleadoId, null, tipo, fechaHora, ip, foto, PunchOrigin.REMOTE, ubicacion,
                siteId, otraSede, siteId == null, null);
    }

    /** La que agrega la ADMIN al corregir: sin foto, sin ubicación ni sede, con la corrección que la explica. */
    public static Punch manual(Long companyId, Long empleadoId, PunchType tipo, Instant fechaHora, String ip,
                               Long correccionId) {
        return new Punch(null, companyId, empleadoId, null, tipo, fechaHora, ip, null, PunchOrigin.MANUAL, null, null,
                false, false, correccionId);
    }

    public Punch conId(Long nuevoId) {
        return new Punch(nuevoId, companyId, empleadoId, equipoId, tipo, fechaHora, ip, foto, origen, ubicacion,
                siteId, otraSede, teletrabajo, correccionId);
    }
}
