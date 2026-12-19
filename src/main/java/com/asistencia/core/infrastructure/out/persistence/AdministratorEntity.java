package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.Administrator.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "administrator")
public class AdministratorEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(nullable = false, length = 120)
    public String name;

    @Column(nullable = false, unique = true, length = 254)
    public String email;

    @Column(name = "password_hash", length = 60)
    public String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Role role;

    @Column(nullable = false)
    public boolean active = true;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    /** El empleado que es esta misma persona (V23), o null. */
    @Column(name = "employee_id")
    public Long employeeId;
}
