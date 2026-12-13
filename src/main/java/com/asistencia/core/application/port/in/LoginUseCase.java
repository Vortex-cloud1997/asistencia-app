package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.EmployeeSession.Channel;

import com.asistencia.core.domain.model.Employee;

public interface LoginUseCase {

    /**
     * Ingreso con código y PIN en un canal. Un ingreso válido cierra la sesión anterior del mismo canal.
     * En el canal DESK la empresa debe estar en el modo escritorio (si no, el mismo error de credenciales).
     */
    StartedSession iniciar(String empresa, String codigo, String pin, String ip, Channel canal);

    /** {@code tokenSesion} va en la cookie; en la base solo queda su hash. */
    record StartedSession(Employee empleado, String tokenSesion) {
    }
}
