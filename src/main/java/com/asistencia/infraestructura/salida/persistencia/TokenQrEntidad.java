package com.asistencia.infraestructura.salida.persistencia;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "token_qr")
public class TokenQrEntidad {

    @Id
    public UUID valor;              // el valor del QR es la clave

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "empleado_id", nullable = false)
    public Long empleadoId;

    @Column(name = "session_id", nullable = false)
    public Long sessionId;

    /** Solo lectura: se escribe por {@code empleadoId} para no depender del proxy perezoso. */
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
