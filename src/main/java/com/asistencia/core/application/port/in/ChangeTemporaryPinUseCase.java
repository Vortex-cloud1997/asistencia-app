package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.EmployeeSession.Channel;

/** El empleado reemplaza el PIN temporal por uno propio, con la sesión que abrió con el temporal. */
public interface ChangeTemporaryPinUseCase {

    /** Desde el celular o desde la PC: cada uno con la sesión de su canal. */
    void definir(String tokenSesion, String pinNuevo, Channel canal);
}
