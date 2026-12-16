package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.PunchMode;
import jakarta.persistence.*;

@Entity
@Table(name = "empleado")
public class EmployeeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "site_id", nullable = false)   // su sede (V14)
    public Long siteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "punch_mode", nullable = false, length = 10)   // cómo marca (V15)
    public PunchMode punchMode;

    @Column(nullable = false, length = 10)   // único por empresa (V4)
    public String codigo;

    @Column(nullable = false, length = 120)
    public String nombre;

    @Column(length = 80)
    public String cargo;

    @Column(name = "pin_hash", nullable = false, length = 60)   // un hash bcrypt mide 60
    public String pinHash;

    @Column(nullable = false)
    public boolean activo = true;

    @Column(name = "pin_temporal", nullable = false)
    public boolean pinTemporal;

    @Column(name = "control_horario", nullable = false)   // false = cargo de confianza (V18)
    public boolean controlHorario = true;
}
