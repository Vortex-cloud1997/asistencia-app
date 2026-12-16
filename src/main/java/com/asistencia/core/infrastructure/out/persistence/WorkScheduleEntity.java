package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Una versión del horario de la empresa con sus días (V18). */
@Entity
@Table(name = "company_schedule")
public class WorkScheduleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "vigente_desde", nullable = false)
    public LocalDate vigenteDesde;

    @Column(name = "tolerancia_min", nullable = false)
    public int toleranciaMin;

    @Column(name = "creado_en", nullable = false)
    public Instant creadoEn;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "company_schedule_day", joinColumns = @JoinColumn(name = "schedule_id"))
    public List<ScheduleDayEmbeddable> dias = new ArrayList<>();
}
