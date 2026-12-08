package com.asistencia.aplicacion.puerto.entrada;

public interface CerrarSesionCasoDeUso {

    /** Revoca la sesión en el servidor. Sin sesión válida no hace nada. */
    void cerrar(String tokenSesion);
}
