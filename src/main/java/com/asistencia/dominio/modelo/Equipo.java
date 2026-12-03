package com.asistencia.dominio.modelo;

import java.time.Duration;
import java.time.Instant;

/**
 * Tablet o laptop fija en la entrada. Su latido le dice al servidor
 * cuál es hoy la IP pública de la empresa.
 */
public class Equipo {

    private final Long id;
    private final String nombre;
    private final String huellaLlave;   // SHA-256 de la llave del equipo, nunca la llave
    private String ultimaIp;
    private Instant ultimoLatido;

    public Equipo(Long id, String nombre, String huellaLlave, String ultimaIp, Instant ultimoLatido) {
        this.id = id;
        this.nombre = nombre;
        this.huellaLlave = huellaLlave;
        this.ultimaIp = ultimaIp;
        this.ultimoLatido = ultimoLatido;
    }

    public void registrarLatido(String ip, Instant ahora) {
        this.ultimaIp = ip;
        this.ultimoLatido = ahora;
    }

    /** ¿El último latido llegó dentro de la ventana? (por ejemplo, los últimos 3 minutos). */
    public boolean tieneLatidoReciente(Instant ahora, Duration ventana) {
        return ultimoLatido != null && !ultimoLatido.isBefore(ahora.minus(ventana));
    }

    public Long id() { return id; }
    public String nombre() { return nombre; }
    public String huellaLlave() { return huellaLlave; }
    public String ultimaIp() { return ultimaIp; }
    public Instant ultimoLatido() { return ultimoLatido; }
}
