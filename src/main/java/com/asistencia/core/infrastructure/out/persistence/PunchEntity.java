package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.PunchType;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "marcacion", indexes = @Index(name = "ix_marcacion_fecha", columnList = "fecha_hora"))
public class PunchEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "empleado_id", nullable = false)
    public Long empleadoId;

    @Column(name = "equipo_id", nullable = false)
    public Long equipoId;

    /** Relación de solo lectura: da el "join" con el nombre del empleado en el reporte. El equipo se
     *  guarda solo como id: la marcación es del núcleo y no conoce la tabla de equipos del modo tablet. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empleado_id", insertable = false, updatable = false)
    public EmployeeEntity empleado;

    @Enumerated(EnumType.STRING)    // reordenar el enum no altera los datos
    @Column(nullable = false, length = 10)
    public PunchType tipo;

    @Column(name = "fecha_hora", nullable = false)
    public Instant fechaHora;

    @Column(nullable = false, length = 45)
    public String ip;

    public byte[] foto;             // bytea (sin @Lob)
}
