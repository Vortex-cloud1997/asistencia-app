package com.asistencia.core.application.port.in;

public interface LogoutUseCase {

    /** Revoca la sesión en el servidor. Sin sesión válida no hace nada. */
    void cerrar(String tokenSesion);
}
