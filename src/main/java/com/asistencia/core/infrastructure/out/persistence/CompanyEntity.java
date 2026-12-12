package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.PunchMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "company")
public class CompanyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 30)
    public String code;

    @Column(nullable = false, length = 120)
    public String name;

    @Column(name = "logo_path", length = 200)
    public String logoPath;

    @Column(name = "primary_color", length = 7)
    public String primaryColor;

    @Column(nullable = false)
    public boolean active = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "punch_mode", nullable = false, length = 10)
    public PunchMode punchMode = PunchMode.TABLET;

    /** NUMERIC(9,6): seis decimales son unos 11 cm, más que suficiente para una oficina. */
    @Column(name = "office_lat", precision = 9, scale = 6)
    public BigDecimal officeLat;

    @Column(name = "office_lng", precision = 9, scale = 6)
    public BigDecimal officeLng;

    @Column(name = "office_radius_m")
    public Integer officeRadiusM;
}
