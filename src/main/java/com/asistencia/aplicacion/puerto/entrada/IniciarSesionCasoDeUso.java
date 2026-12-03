package com.asistencia.aplicacion.puerto.entrada;

import com.asistencia.dominio.modelo.Empleado;

/** Puerto de entrada: el empleado se identifica con su código y su PIN. No revisa la red. */
public interface IniciarSesionCasoDeUso {

    Empleado iniciar(String codigo, String pin);
}
