package com.asistencia.core.application.port.in;

/** El empleado reemplaza el PIN temporal por uno propio, con la sesión que abrió con el temporal. */
public interface ChangeTemporaryPinUseCase {

    void definir(String tokenSesion, String pinNuevo);
}
