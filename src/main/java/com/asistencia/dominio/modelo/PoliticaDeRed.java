package com.asistencia.dominio.modelo;

/**
 * Regla de negocio: ¿dos IPs públicas corresponden a la misma red de la empresa?
 * Hoy es una comparación exacta. Si mañana la empresa tiene varias IPs o un rango,
 * solo cambia esta clase.
 */
public final class PoliticaDeRed {

    private PoliticaDeRed() {
    }

    public static boolean mismaRed(String ipA, String ipB) {
        return ipA != null && ipA.equals(ipB);
    }
}
