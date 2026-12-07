package com.asistencia.aplicacion.puerto.entrada;

import com.asistencia.dominio.modelo.Empleado;

public interface IniciarSesionCasoDeUso {

    Empleado iniciar(String codigo, String pin);
}
