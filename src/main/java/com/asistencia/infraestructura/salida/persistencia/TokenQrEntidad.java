package com.asistencia.infraestructura.salida.persistencia;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "token_qr")
public class TokenQrEntidad {

    @Id
    public UUID valor;              // el id ES el valor del QR: no hace falta otro

    @Column(name = "empleado_id", nullable = false)
    public Long empleadoId;

    /**
     * Solo para la llave foránea y las consultas. Se escribe por empleadoId:
     * leer campos de una relación perezosa (proxy) con acceso directo puede dar null.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empleado_id", insertable = false, updatable = false)
    public EmpleadoEntidad empleado;

    @Column(name = "ip_origen", nullable = false, length = 45)
    public String ipOrigen;

    @Column(name = "creado_en", nullable = false)
    public Instant creadoEn;

    @Column(name = "expira_en", nullable = false)
    public Instant expiraEn;

    @Column(name = "usado_en")
    public Instant usadoEn;
}
