package com.asistencia.mode.desk.application.port.in;

import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.util.UUID;

/** El celular registrado escanea el QR de la PC del mismo empleado y marca con su ubicación y su foto. */
public interface RecordDeskPunchUseCase {

    DeskPunchResult marcar(DeskPunchRequest solicitud);

    /**
     * @param tokenSesion        cookie {@code sesion} del celular
     * @param secretoDispositivo cookie {@code dispositivo} del celular
     * @param token              el valor leído del QR de la PC
     * @param latitud            null si el celular no dio su ubicación
     */
    record DeskPunchRequest(String tokenSesion, String secretoDispositivo, UUID token, Double latitud,
                            Double longitud, Integer precisionM, byte[] foto, String ip) {
    }

    /**
     * @param distanciaM null si no hubo ubicación
     * @param sede       la sede donde quedó (null si fue fuera de zona)
     * @param otraSede   true si no es la sede del empleado (se registró igual)
     * @param teletrabajo marcó lejos de las sedes en un día de teletrabajo (no cuenta como fuera de zona)
     */
    record DeskPunchResult(String nombre, String iniciales, String cargo, PunchType tipo, Instant fechaHora,
                           boolean fueraDeZona, Integer distanciaM, String sede, boolean otraSede,
                           boolean teletrabajo) {
    }
}
