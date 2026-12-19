package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "privacy_ack")
public class PrivacyAckEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "employee_id", nullable = false)
    public Long employeeId;

    @Column(name = "notice_id")
    public Long noticeId;

    @Column(name = "version_base")
    public Integer versionBase;

    @Column(name = "aceptado_en", nullable = false)
    public Instant aceptadoEn;
}
