package com.asistencia.aplicacion.puerto.entrada;

/** Puerto de entrada: la tablet avisa "sigo aquí" y así el servidor conoce la IP de la empresa. */
public interface RegistrarLatidoCasoDeUso {

    void registrar(String llaveEquipo, String ip);
}
