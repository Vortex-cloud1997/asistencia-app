package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.LeaveRequest.LeaveOrigin;
import com.asistencia.core.domain.model.LeaveRequest.LeaveStatus;
import com.asistencia.core.domain.model.LeaveRequest.LeaveType;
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
@Table(name = "leave_request")
public class LeaveRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "employee_id", nullable = false)
    public Long employeeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public LeaveType tipo;

    @Column(nullable = false)
    public LocalDate desde;

    @Column(nullable = false)
    public LocalDate hasta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    public LeaveStatus estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    public LeaveOrigin origen;

    @Column(name = "registrado_por")
    public Long registradoPor;

    @Column(name = "aprobado_por")
    public Long aprobadoPor;

    @Column(name = "aprobado_en")
    public Instant aprobadoEn;

    @Column(name = "anulado_por")
    public Long anuladoPor;

    @Column(name = "anulado_en")
    public Instant anuladoEn;

    @Column(length = 200)
    public String observacion;

    @Column(name = "creado_en", nullable = false)
    public Instant creadoEn;
}
