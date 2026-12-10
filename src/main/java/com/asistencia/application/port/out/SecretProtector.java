package com.asistencia.application.port.out;

public interface SecretProtector {

    /** Compara un PIN con su hash. */
    boolean pinCoincide(String pin, String pinHash);

    /**
     * Huella determinista de la llave de un equipo, para poder buscar por ella.
     * Es aceptable porque la llave es larga y aleatoria (no aplicaría a un PIN).
     */
    String huellaDeLlave(String llave);

    /** Hash bcrypt de una contraseña del panel. */
    String hashContrasena(String contrasena);

    boolean contrasenaCoincide(String contrasena, String hash);

    /** Valor aleatorio impredecible (256 bits), apto para una cookie de sesión. */
    String nuevoSecretoAleatorio();
}
