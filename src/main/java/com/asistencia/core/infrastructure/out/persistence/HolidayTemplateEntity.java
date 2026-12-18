package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

@Entity
@Table(name = "holiday_template")
public class HolidayTemplateEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Integer anio;

    @Column(nullable = false, unique = true)
    public LocalDate fecha;

    @Column(nullable = false, length = 80)
    public String nombre;
}
