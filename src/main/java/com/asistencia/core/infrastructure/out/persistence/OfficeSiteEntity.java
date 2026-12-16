package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "office_site")
public class OfficeSiteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(nullable = false, length = 80)
    public String nombre;

    /** NUMERIC(9,6): seis decimales son unos 11 cm, más que suficiente para una oficina. */
    @Column(precision = 9, scale = 6)
    public BigDecimal latitud;

    @Column(precision = 9, scale = 6)
    public BigDecimal longitud;

    @Column(name = "radio_m")
    public Integer radioM;

    @Column(nullable = false)
    public boolean principal;

    @Column(nullable = false)
    public boolean activa = true;
}
