package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.AuditEntry;

import java.util.List;

/** La bitácora de auditoría: solo se agrega. Se escribe en la misma transacción que el cambio. */
public interface AuditLog {

    void registrar(AuditEntry entrada);

    /** Las de la empresa, lo más reciente primero. */
    List<AuditEntry> deEmpresa(Long companyId, int pagina, int tamano);
}
