package com.asistencia.infraestructura.salida.seguridad;

import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import jakarta.enterprise.context.ApplicationScoped;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@ApplicationScoped
public class ProtectorDeSecretosAdaptador implements ProtectorDeSecretos {

    private static final SecureRandom ALEATORIO = new SecureRandom();

    @Override
    public boolean pinCoincide(String pin, String pinHash) {
        if (pin == null || pinHash == null) {
            return false;
        }
        try {
            return BCrypt.checkpw(pin, pinHash);
        } catch (IllegalArgumentException hashMalFormado) {
            return false;   // hash dañado: rechazar en vez de fallar con 500
        }
    }

    @Override
    public String huellaDeLlave(String llave) {
        try {
            byte[] huella = MessageDigest.getInstance("SHA-256")
                    .digest((llave == null ? "" : llave).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(huella);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM siempre trae SHA-256", e);
        }
    }

    @Override
    public String nuevoSecretoAleatorio() {
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
