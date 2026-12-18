package com.asistencia.core.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Una línea del libro de actas: quién cambió qué, cuándo y cómo quedó. Solo se agrega; nunca se edita ni se borra.
 * {@code cambios} lleva solo los campos que cambiaron y nunca datos sensibles (PIN, llaves, enlaces, contraseñas):
 * el constructor rechaza esos campos para que un descuido no termine guardado para siempre.
 *
 * @param accion     qué se hizo, en mayúsculas (por ejemplo {@code COMPANY_RULES_UPDATED})
 * @param entidad    sobre qué (por ejemplo {@code COMPANY})
 * @param employeeId el empleado afectado, si lo hay: permite filtrar el historial por empleado
 * @param companyId  null solo en cambios globales del operador (por ejemplo, la plantilla de feriados)
 */
public record AuditEntry(Long id, Long companyId, Actor actor, String accion, String entidad, Long entidadId,
                         Long employeeId, Map<String, Change> cambios, String ip, Instant creadoEn) {

    /** Partes de nombre de campo que nunca se guardan en {@code cambios}. */
    private static final Set<String> CAMPOS_PROHIBIDOS = Set.of("pin", "key", "llave", "link", "enlace", "token",
            "password", "contrasena", "secret");

    public AuditEntry {
        if (companyId == null && actor.tipo() != ActorType.OPERATOR) {
            throw new IllegalArgumentException("Solo el operador hace cambios globales (sin empresa)");
        }
        cambios = Collections.unmodifiableMap(new LinkedHashMap<>(cambios));   // conserva el orden
        cambios.keySet().forEach(AuditEntry::exigirCampoPermitido);
    }

    public static AuditEntry nueva(Long companyId, Actor actor, AuditAction accion, Long entidadId, Long employeeId,
                                   Map<String, Change> cambios, String ip, Instant ahora) {
        return new AuditEntry(null, companyId, actor, accion.name(), accion.entidad(), entidadId, employeeId, cambios,
                ip, ahora);
    }

    private static void exigirCampoPermitido(String campo) {
        String minusculas = campo.toLowerCase(Locale.ROOT);
        if (CAMPOS_PROHIBIDOS.stream().anyMatch(minusculas::contains)) {
            throw new IllegalArgumentException("La bitácora no guarda datos sensibles: " + campo);
        }
    }

    /** @param nombre una copia: el acta no cambia si después la renombran */
    public record Actor(ActorType tipo, Long id, String nombre) {

        public static Actor administradora(Long id, String nombre) {
            return new Actor(ActorType.ADMIN, id, nombre);
        }

        public static Actor operador() {
            return new Actor(ActorType.OPERATOR, null, "Operador");
        }

        public boolean esAdministradora(Long administratorId) {
            return tipo == ActorType.ADMIN && id != null && id.equals(administratorId);
        }
    }

    public enum ActorType {
        /** Una administradora de la empresa, desde el panel. */
        ADMIN,
        /** El operador de la plataforma, con su llave. */
        OPERATOR
    }

    public record Change(Object antes, Object despues) {

        /** Algo que antes no estaba (un alta). */
        public static Change nuevo(Object despues) {
            return new Change(null, despues);
        }

        /** Algo que deja de estar (una baja o un período quitado). */
        public static Change quitado(Object antes) {
            return new Change(antes, null);
        }
    }
}
