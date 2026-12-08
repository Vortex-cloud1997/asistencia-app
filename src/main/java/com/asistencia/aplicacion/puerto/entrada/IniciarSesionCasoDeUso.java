package com.asistencia.aplicacion.puerto.entrada;

import com.asistencia.dominio.modelo.Empleado;

public interface IniciarSesionCasoDeUso {

    SesionIniciada iniciar(String empresa, String codigo, String pin, String ip);

    /** {@code tokenSesion} va en la cookie; en la base solo queda su hash. */
    record SesionIniciada(Empleado empleado, String tokenSesion) {
    }
}
