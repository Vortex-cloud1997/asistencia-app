package com.asistencia.aplicacion.puerto.salida;

/**
 * Puerto de salida para el manejo de secretos. El dominio no sabe si es bcrypt o SHA-256:
 * eso lo decide el adaptador.
 */
public interface ProtectorDeSecretos {

    /** Compara un PIN escrito con su hash guardado (bcrypt: lento a propósito). */
    boolean pinCoincide(String pin, String pinHash);

    /**
     * Huella de la llave de un equipo (SHA-256). Se puede buscar por ella porque es siempre igual
     * para la misma llave; sirve porque la llave es larga y aleatoria, no como un PIN de 4 dígitos.
     */
    String huellaDeLlave(String llave);
}
