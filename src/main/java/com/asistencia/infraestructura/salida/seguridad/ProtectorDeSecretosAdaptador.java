package com.asistencia.infraestructura.salida.seguridad;

import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import jakarta.enterprise.context.ApplicationScoped;
import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@ApplicationScoped
public class ProtectorDeSecretosAdaptador implements ProtectorDeSecretos {

    @Override
    public boolean pinCoincide(String pin, String pinHash) {
        if (pin == null || pinHash == null) {
            return false;
        }
        try {
            return BCrypt.checkpw(pin, pinHash);
        } catch (IllegalArgumentException hashMalFormado) {
            return false;   // un hash dañado en la base no debe tumbar el login con un 500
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
}
