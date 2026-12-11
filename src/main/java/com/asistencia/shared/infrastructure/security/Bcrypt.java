package com.asistencia.shared.infrastructure.security;

import org.mindrot.jbcrypt.BCrypt;

/** Hash lento para secretos que elige una persona (PIN, contraseña). */
public final class Bcrypt {

    private Bcrypt() {
    }

    /** @param cost factor de trabajo: cada +1 duplica el tiempo de cálculo */
    public static String hash(String plain, int cost) {
        return BCrypt.hashpw(plain, BCrypt.gensalt(cost));
    }

    /** Nunca falla: con datos nulos o un hash dañado responde false (en vez de un 500). */
    public static boolean matches(String plain, String hash) {
        if (plain == null || hash == null) {
            return false;
        }
        try {
            return BCrypt.checkpw(plain, hash);
        } catch (IllegalArgumentException hashMalFormado) {
            return false;
        }
    }
}
