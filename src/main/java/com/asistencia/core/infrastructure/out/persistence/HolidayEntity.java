package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.Holiday.Origin;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "holiday")
public class HolidayEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(nullable = false)
    public LocalDate fecha;

    @Column(nullable = false, length = 80)
    public String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    public Origin origen;

    @Column(name = "creado_en", nullable = false)
    public Instant creadoEn;
}
