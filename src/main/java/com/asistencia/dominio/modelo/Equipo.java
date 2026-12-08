package com.asistencia.dominio.modelo;

import java.time.Duration;
import java.time.Instant;

/** Equipo de la entrada. Su latido indica la IP pública actual de la empresa. */
public class Equipo {

    private final Long id;
    private final Long companyId;
    private final String nombre;
    private final String huellaLlave;   // SHA-256 de la llave del equipo, nunca la llave
    private String ultimaIp;
    private Instant ultimoLatido;

    public Equipo(Long id, Long companyId, String nombre, String huellaLlave, String ultimaIp, Instant ultimoLatido) {
        this.id = id;
        this.companyId = companyId;
        this.nombre = nombre;
        this.huellaLlave = huellaLlave;
        this.ultimaIp = ultimaIp;
        this.ultimoLatido = ultimoLatido;
    }

    public void registrarLatido(String ip, Instant ahora) {
        this.ultimaIp = ip;
        this.ultimoLatido = ahora;
    }

    /** ¿El último latido llegó dentro de la ventana? */
    public boolean tieneLatidoReciente(Instant ahora, Duration ventana) {
        return ultimoLatido != null && !ultimoLatido.isBefore(ahora.minus(ventana));
    }

    public Long id() { return id; }
    public Long companyId() { return companyId; }
    public String nombre() { return nombre; }
    public String huellaLlave() { return huellaLlave; }
    public String ultimaIp() { return ultimaIp; }
    public Instant ultimoLatido() { return ultimoLatido; }
}
