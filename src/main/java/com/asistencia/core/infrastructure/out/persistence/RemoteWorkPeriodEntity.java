package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "remote_work_period")
public class RemoteWorkPeriodEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "employee_id", nullable = false)
    public Long employeeId;

    @Column(nullable = false)
    public LocalDate desde;

    @Column(nullable = false)
    public LocalDate hasta;

    @Column(name = "creado_por", nullable = false)
    public Long creadoPor;

    @Column(name = "creado_en", nullable = false)
    public Instant creadoEn;
}
