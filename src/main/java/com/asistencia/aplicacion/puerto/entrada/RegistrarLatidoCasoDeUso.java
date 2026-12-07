package com.asistencia.aplicacion.puerto.entrada;

/** El latido del equipo registra la IP pública actual de la empresa. */
public interface RegistrarLatidoCasoDeUso {

    void registrar(String llaveEquipo, String ip);
}
