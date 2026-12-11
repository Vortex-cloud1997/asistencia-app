package com.asistencia.mode.tablet.application.port.in;

/** El latido del equipo registra la IP pública actual de la empresa. */
public interface RecordHeartbeatUseCase {

    void registrar(String llaveEquipo, String ip);
}
