package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "login_failure")
public class LoginFailureEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_code", nullable = false, length = 30)
    public String companyCode;

    @Column(name = "employee_code", nullable = false, length = 254)   // código de empleado o correo del panel
    public String employeeCode;

    @Column(nullable = false, length = 45)
    public String ip;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}
