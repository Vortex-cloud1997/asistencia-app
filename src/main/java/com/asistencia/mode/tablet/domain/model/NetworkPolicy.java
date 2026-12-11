package com.asistencia.mode.tablet.domain.model;

/** Comparación exacta de IPs públicas. Si la empresa usa varias IPs o un rango, se ajusta aquí. */
public final class NetworkPolicy {

    private NetworkPolicy() {
    }

    public static boolean mismaRed(String ipA, String ipB) {
        return ipA != null && ipA.equals(ipB);
    }
}
