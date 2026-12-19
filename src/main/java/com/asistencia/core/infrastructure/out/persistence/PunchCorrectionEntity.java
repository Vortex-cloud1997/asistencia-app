package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.PunchCorrection.Action;
import com.asistencia.core.domain.model.PunchCorrection.Origin;
import com.asistencia.core.domain.model.PunchCorrection.Reason;
import com.asistencia.core.domain.model.PunchCorrection.Status;
import com.asistencia.core.domain.model.PunchType;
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
@Table(name = "punch_correction")
public class PunchCorrectionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "company_id", nullable = false)
    public Long companyId;

    @Column(name = "employee_id", nullable = false)
    public Long employeeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    public Action accion;

    @Column(name = "marcacion_id")
    public Long marcacionId;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    public PunchType tipo;

    @Column(name = "fecha_hora")
    public Instant fechaHora;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Reason motivo;

    @Column(length = 200)
    public String nota;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    public Status estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    public Origin origen;

    @Column(name = "registrado_por")
    public Long registradoPor;

    @Column(name = "aprobado_por")
    public Long aprobadoPor;

    @Column(name = "aprobado_en")
    public Instant aprobadoEn;

    @Column(nullable = false)
    public boolean autocorreccion;

    @Column(name = "creado_en", nullable = false)
    public Instant creadoEn;
}
