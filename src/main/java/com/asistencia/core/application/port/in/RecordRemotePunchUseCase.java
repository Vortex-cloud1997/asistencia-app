package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;

/**
 * Marcar desde casa con la app, sin QR: solo quien marca con tablet y solo en sus días de teletrabajo (los registra
 * la ADMIN). Es una prueba de presencia más débil que el QR; la respaldan la foto, la ubicación y la autorización.
 */
public interface RecordRemotePunchUseCase {

    RemotePunchResult marcar(RemotePunchRequest solicitud);

    /** @param latitud null si el celular no dio su ubicación */
    record RemotePunchRequest(String tokenSesion, Double latitud, Double longitud, Integer precisionM, byte[] foto,
                              String ip) {
    }

    /**
     * @param sinUbicacion el celular no dio su ubicación (se registró igual)
     * @param distanciaM   a su sede (null sin ubicación o si su sede no tiene ubicación)
     * @param sede         la sede donde cayó, si cayó en una (entonces no cuenta como teletrabajo)
     * @param otraSede     cayó en una sede que no es la suya
     * @param teletrabajo  quedó registrada como teletrabajo (fuera de las sedes)
     */
    record RemotePunchResult(String nombre, String iniciales, String cargo, PunchType tipo, Instant fechaHora,
                             boolean sinUbicacion, Integer distanciaM, String sede, boolean otraSede,
                             boolean teletrabajo) {
    }
}
