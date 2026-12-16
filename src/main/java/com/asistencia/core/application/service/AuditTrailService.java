package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.AuditTrailUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.domain.model.AuditEntry;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class AuditTrailService implements AuditTrailUseCase {

    private final AuditLog auditoria;

    public AuditTrailService(AuditLog auditoria) {
        this.auditoria = auditoria;
    }

    @Override
    public List<AuditView> listar(Long companyId, int pagina) {
        return auditoria.deEmpresa(companyId, Math.max(pagina, 0), TAMANO_PAGINA).stream()
                .map(AuditTrailService::vista)
                .toList();
    }

    private static AuditView vista(AuditEntry e) {
        Map<String, ChangeView> cambios = new LinkedHashMap<>();
        e.cambios().forEach((campo, c) -> cambios.put(campo, new ChangeView(c.antes(), c.despues())));
        return new AuditView(e.id(), e.creadoEn(), e.actor().tipo(), e.actor().nombre(), e.accion(), e.entidad(),
                e.entidadId(), cambios);
    }
}
