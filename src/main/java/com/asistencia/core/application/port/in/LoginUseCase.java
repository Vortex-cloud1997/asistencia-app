package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;

public interface LoginUseCase {

    /**
     * Ingreso con código y PIN en un canal. Un ingreso válido cierra la sesión anterior del mismo canal.
     * En el canal DESK la empresa debe estar en el modo escritorio (si no, el mismo error de credenciales).
     */
    StartedSession iniciar(String empresa, String codigo, String pin, String ip, Channel canal);

    /**
     * Igual, con el secreto del celular (cookie {@code dispositivo}): un modo puede exigir que sea el celular
     * registrado del empleado (ver {@code MobileDeviceGuard}).
     */
    StartedSession iniciar(String empresa, String codigo, String pin, String ip, Channel canal, String dispositivo);

    /** {@code tokenSesion} va en la cookie; en la base solo queda su hash. */
    /** @param dispositivoNuevo secreto que el celular debe guardar en su cookie, o null si no hay nada que guardar */
    record StartedSession(Employee empleado, String tokenSesion, String dispositivoNuevo) {
    }
}
