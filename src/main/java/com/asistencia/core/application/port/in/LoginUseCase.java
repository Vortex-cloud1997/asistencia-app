package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.Employee;

public interface LoginUseCase {

    StartedSession iniciar(String empresa, String codigo, String pin, String ip);

    /** {@code tokenSesion} va en la cookie; en la base solo queda su hash. */
    record StartedSession(Employee empleado, String tokenSesion) {
    }
}
