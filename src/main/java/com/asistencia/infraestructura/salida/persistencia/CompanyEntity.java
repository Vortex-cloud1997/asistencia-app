package com.asistencia.infraestructura.salida.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "company")
public class CompanyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 30)
    public String code;

    @Column(nullable = false, length = 120)
    public String name;

    @Column(name = "logo_path", length = 200)
    public String logoPath;

    @Column(name = "primary_color", length = 7)
    public String primaryColor;

    @Column(nullable = false)
    public boolean active = true;
}
