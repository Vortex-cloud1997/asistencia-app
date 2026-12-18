package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.domain.model.AuditEntry.ActorType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

/**
 * Solo se inserta: la base rechaza UPDATE y DELETE en esta tabla (V17). {@code @Immutable} le dice lo mismo a
 * Hibernate: sin él, el chequeo de cambios veía «distinto» el JSON de {@code cambios} (otro orden de las llaves)
 * y mandaba un UPDATE al terminar la transacción, que el trigger rechazaba.
 */
@Entity
@Immutable
@Table(name = "audit_log")
public class AuditEntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    /** null solo en cambios globales del operador (V21). */
    @Column(name = "company_id")
    public Long companyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 10)
    public ActorType actorType;

    @Column(name = "actor_id")
    public Long actorId;

    @Column(name = "actor_name", nullable = false, length = 120)
    public String actorName;

    @Column(nullable = false, length = 50)
    public String accion;

    @Column(nullable = false, length = 30)
    public String entidad;

    @Column(name = "entidad_id")
    public Long entidadId;

    /** El empleado afectado, si lo hay (V19). */
    @Column(name = "employee_id")
    public Long employeeId;

    /** {"campo": {"antes": x, "despues": y}} */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    public Map<String, Map<String, Object>> cambios;

    @Column(length = 45)
    public String ip;

    @Column(name = "creado_en", nullable = false)
    public Instant creadoEn;
}
