package com.asistencia.core.infrastructure.out.security;

import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.shared.infrastructure.security.Bcrypt;
import com.asistencia.shared.infrastructure.security.Fingerprints;
import com.asistencia.shared.infrastructure.security.RandomSecrets;
import jakarta.enterprise.context.ApplicationScoped;

/** Adapta las herramientas genéricas de {@code shared} al vocabulario de asistencia (PIN, contraseña, llave). */
@ApplicationScoped
public class SecretProtectorAdapter implements SecretProtector {

    private static final int COSTO_PIN = 10;
    private static final int COSTO_CONTRASENA = 12;
    private static final int LARGO_PIN = 4;
    private static final int BYTES_SECRETO = 32;

    @Override
    public boolean pinCoincide(String pin, String pinHash) {
        return Bcrypt.matches(pin, pinHash);   // tolerante a nulos y a hashes dañados
    }

    @Override
    public String hashPin(String pin) {
        return Bcrypt.hash(pin, COSTO_PIN);
    }

    @Override
    public String nuevoPinTemporal() {
        String pin;
        do {
            pin = RandomSecrets.digits(LARGO_PIN);
        } while (Employee.esObvio(pin));
        return pin;
    }

    @Override
    public String hashContrasena(String contrasena) {
        return Bcrypt.hash(contrasena, COSTO_CONTRASENA);
    }

    @Override
    public boolean contrasenaCoincide(String contrasena, String hash) {
        return Bcrypt.matches(contrasena, hash);
    }

    @Override
    public String huellaDeLlave(String llave) {
        return Fingerprints.sha256Hex(llave);
    }

    @Override
    public String nuevoSecretoAleatorio() {
        return RandomSecrets.urlSafeToken(BYTES_SECRETO);
    }
}
