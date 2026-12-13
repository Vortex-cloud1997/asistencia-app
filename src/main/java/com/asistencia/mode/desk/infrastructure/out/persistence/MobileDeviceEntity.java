package com.asistencia.mode.desk.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "employee_device")
public class MobileDeviceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "employee_id", nullable = false)
    public Long employeeId;

    @Column(name = "secret_hash", nullable = false, unique = true, length = 64)
    public String secretHash;

    @Column(name = "registered_at", nullable = false)
    public Instant registeredAt;

    @Column(name = "revoked_at")
    public Instant revokedAt;
}
