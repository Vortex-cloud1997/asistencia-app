package com.asistencia.dominio.modelo;

/** Comparación exacta de IPs públicas. Si la empresa usa varias IPs o un rango, se ajusta aquí. */
public final class PoliticaDeRed {

    private PoliticaDeRed() {
    }

    public static boolean mismaRed(String ipA, String ipB) {
        return ipA != null && ipA.equals(ipB);
    }
}
