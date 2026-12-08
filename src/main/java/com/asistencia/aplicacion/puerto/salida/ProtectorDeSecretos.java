package com.asistencia.aplicacion.puerto.salida;

public interface ProtectorDeSecretos {

    /** Compara un PIN con su hash. */
    boolean pinCoincide(String pin, String pinHash);

    /**
     * Huella determinista de la llave de un equipo, para poder buscar por ella.
     * Es aceptable porque la llave es larga y aleatoria (no aplicaría a un PIN).
     */
    String huellaDeLlave(String llave);

    /** Valor aleatorio impredecible (256 bits), apto para una cookie de sesión. */
    String nuevoSecretoAleatorio();
}
