package com.asistencia.core.application.port.out;

public interface SecretProtector {

    /** Compara un PIN con su hash. */
    boolean pinCoincide(String pin, String pinHash);

    /**
     * Huella determinista de la llave de un equipo, para poder buscar por ella.
     * Es aceptable porque la llave es larga y aleatoria (no aplicaría a un PIN).
     */
    String huellaDeLlave(String llave);

    /** Hash bcrypt de un PIN (mismo costo que los existentes, para que el ingreso siga siendo rápido). */
    String hashPin(String pin);

    /** PIN aleatorio de 4 dígitos que no es obvio (ni 0000 ni 1234). */
    String nuevoPinTemporal();

    /** Hash bcrypt de una contraseña del panel. */
    String hashContrasena(String contrasena);

    boolean contrasenaCoincide(String contrasena, String hash);

    /** Valor aleatorio impredecible (256 bits), apto para una cookie de sesión. */
    String nuevoSecretoAleatorio();
}
