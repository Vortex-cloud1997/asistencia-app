package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.AuditEntry;

import java.time.Instant;
import java.util.List;

/** La bitácora de auditoría: solo se agrega. Se escribe en la misma transacción que el cambio. */
public interface AuditLog {

    void registrar(AuditEntry entrada);

    /** Las de la empresa que cumplen el filtro, lo más reciente primero. */
    List<AuditEntry> deEmpresa(Long companyId, Filtro filtro, int pagina, int tamano);

    /**
     * Cada campo es opcional (null = sin ese filtro).
     *
     * @param desde incluido · @param hasta excluido
     */
    record Filtro(String accion, Long employeeId, Instant desde, Instant hasta) {

        public static final Filtro NINGUNO = new Filtro(null, null, null, null);
    }
}
