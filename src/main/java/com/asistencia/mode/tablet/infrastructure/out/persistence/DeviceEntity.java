package com.asistencia.mode.tablet.infrastructure.out.persistence;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "equipo")
public class DeviceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "site_id", nullable = false)   // su sede (V14)
    public Long siteId;

    @Column(nullable = false, length = 80)
    public String nombre;

    @Column(name = "huella_llave", nullable = false, unique = true, length = 64)   // SHA-256 en hex
    public String huellaLlave;

    @Column(name = "ultima_ip", length = 45)   // 45 caracteres = cabe una IPv6
    public String ultimaIp;

    @Column(name = "ultimo_latido")
    public Instant ultimoLatido;

    @Column(nullable = false)
    public boolean activo = true;
}
