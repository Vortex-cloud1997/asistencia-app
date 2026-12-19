package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "privacy_notice")
public class PrivacyNoticeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(nullable = false)
    public int version;

    @Column(nullable = false, length = 8000)
    public String texto;

    @Column(length = 200)
    public String contacto;

    @Column(name = "dias_conservacion", nullable = false)
    public int diasConservacion;

    @Column(name = "publicado_por")
    public Long publicadoPor;

    @Column(name = "publicado_en", nullable = false)
    public Instant publicadoEn;
}
