package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;
import jakarta.persistence.*;

import java.math.BigDecimal;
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

    @Column(name = "equipo_id")
    public Long equipoId;           // null en las del modo escritorio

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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    public PunchOrigin origen = PunchOrigin.TABLET;

    // Ubicación del celular (modo escritorio)
    @Column(precision = 9, scale = 6)
    public BigDecimal latitud;

    @Column(precision = 9, scale = 6)
    public BigDecimal longitud;

    @Column(name = "precision_m")
    public Integer precisionM;

    @Column(name = "distancia_m")
    public Integer distanciaM;

    @Column(name = "fuera_de_zona", nullable = false)
    public boolean fueraDeZona;

    /** La sede donde se marcó (V14); null si fue fuera de zona. */
    @Column(name = "site_id")
    public Long siteId;

    @Column(name = "otra_sede", nullable = false)
    public boolean otraSede;

    @Column(nullable = false)   // V16
    public boolean teletrabajo;

    /** La corrección que creó esta marca (solo las MANUAL, V23). */
    @Column(name = "correccion_id")
    public Long correccionId;

    /** La corrección que la anuló (V23); null = vale. Una anulada no cuenta en ningún cálculo. */
    @Column(name = "anulada_por")
    public Long anuladaPor;

    /** V25: cuándo se le borraron la foto y la ubicación por el plazo del aviso de privacidad (null: no se borraron). */
    @Column(name = "datos_borrados_en")
    public Instant datosBorradosEn;
}
