package com.asistencia.core.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Una línea del libro de actas: quién cambió qué, cuándo y cómo quedó. Solo se agrega; nunca se edita ni se borra.
 * {@code cambios} lleva solo los campos que cambiaron y nunca datos sensibles (PIN, secretos, motivos).
 *
 * @param accion   qué se hizo, en mayúsculas (por ejemplo {@code COMPANY_RULES_UPDATED})
 * @param entidad  sobre qué (por ejemplo {@code COMPANY})
 */
public record AuditEntry(Long id, Long companyId, Actor actor, String accion, String entidad, Long entidadId,
                         Map<String, Change> cambios, String ip, Instant creadoEn) {

    public static final String REGLAS_CAMBIADAS = "COMPANY_RULES_UPDATED";
    public static final String EMPRESA = "COMPANY";
    public static final String HORARIO_PROGRAMADO = "SCHEDULE_SAVED";
    public static final String HORARIO_CANCELADO = "SCHEDULE_CANCELLED";
    public static final String HORARIO = "SCHEDULE";
    public static final String CONTROL_HORARIO_CAMBIADO = "EMPLOYEE_ATTENDANCE_CONTROL_CHANGED";
    public static final String EMPLEADO = "EMPLOYEE";

    public AuditEntry {
        cambios = Collections.unmodifiableMap(new LinkedHashMap<>(cambios));   // conserva el orden
    }

    public static AuditEntry nueva(Long companyId, Actor actor, String accion, String entidad, Long entidadId,
                                   Map<String, Change> cambios, String ip, Instant ahora) {
        return new AuditEntry(null, companyId, actor, accion, entidad, entidadId, cambios, ip, ahora);
    }

    /** @param nombre una copia: el acta no cambia si después la renombran */
    public record Actor(ActorType tipo, Long id, String nombre) {

        public static Actor administradora(Long id, String nombre) {
            return new Actor(ActorType.ADMIN, id, nombre);
        }

        public static Actor operador() {
            return new Actor(ActorType.OPERATOR, null, "Operador");
        }
    }

    public enum ActorType {
        /** Una administradora de la empresa, desde el panel. */
        ADMIN,
        /** El operador de la plataforma, con su llave. */
        OPERATOR
    }

    public record Change(Object antes, Object despues) {
    }
}
