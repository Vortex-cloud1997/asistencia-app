package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.OutOfZonePolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Una fila por empresa, solo cuando su ADMIN guardó sus reglas (V17). */
@Entity
@Table(name = "company_rules")
public class CompanyRulesEntity {

    @Id
    @Column(name = "company_id")
    public Long companyId;

    @Column(name = "intervalo_minimo_s", nullable = false)
    public int intervaloMinimoS;

    @Column(name = "duracion_max_jornada_h", nullable = false)
    public int duracionMaxJornadaH;

    @Enumerated(EnumType.STRING)
    @Column(name = "fuera_de_zona", nullable = false, length = 10)
    public OutOfZonePolicy fueraDeZona;

    @Column(name = "validar_red", nullable = false)
    public boolean validarRed;

    @Column(nullable = false)
    public int version;

    @Column(name = "actualizado_en", nullable = false)
    public Instant actualizadoEn;
}
