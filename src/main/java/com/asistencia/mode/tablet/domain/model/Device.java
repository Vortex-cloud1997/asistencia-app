package com.asistencia.mode.tablet.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.mode.tablet.domain.error.TabletError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.Duration;
import java.time.Instant;

/** Equipo de la entrada. Su latido indica la IP pública actual de la empresa. */
public class Device {

    private final Long id;
    private final Long companyId;
    private final Long siteId;          // la sede donde está la tablet
    private final String nombre;
    private final String huellaLlave;   // SHA-256 de la llave del equipo, nunca la llave
    private String ultimaIp;
    private Instant ultimoLatido;
    private boolean activo;

    public Device(Long id, Long companyId, Long siteId, String nombre, String huellaLlave, String ultimaIp,
                  Instant ultimoLatido, boolean activo) {
        this.id = id;
        this.companyId = companyId;
        this.siteId = siteId;
        this.nombre = nombre;
        this.huellaLlave = huellaLlave;
        this.ultimaIp = ultimaIp;
        this.ultimoLatido = ultimoLatido;
        this.activo = activo;
    }

    /** Tablet recién registrada: activa y sin latidos. */
    public static Device nuevo(Long companyId, Long siteId, String nombre, String huellaLlave) {
        if (nombre == null || nombre.isBlank() || nombre.length() > 80) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        return new Device(null, companyId, siteId, nombre.strip(), huellaLlave, null, null, true);
    }

    /** Una tablet desactivada se trata igual que una llave desconocida. */
    public void exigirActivo() {
        if (!activo) {
            throw new DomainException(TabletError.EQUIPO_NO_AUTORIZADO);
        }
    }

    public void desactivar() {
        this.activo = false;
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
    public Long siteId() { return siteId; }
    public String nombre() { return nombre; }
    public String huellaLlave() { return huellaLlave; }
    public String ultimaIp() { return ultimaIp; }
    public Instant ultimoLatido() { return ultimoLatido; }
    public boolean activo() { return activo; }
}
