package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.AuditTrailUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@ApplicationScoped
public class AuditTrailService implements AuditTrailUseCase {

    /** Un código de acción: mayúsculas y guion bajo, como se guarda. */
    private static final Pattern CODIGO_DE_ACCION = Pattern.compile("[A-Z_]{1,50}");

    private final AuditLog auditoria;
    private final AttendanceRules reglas;

    public AuditTrailService(AuditLog auditoria, AttendanceRules reglas) {
        this.auditoria = auditoria;
        this.reglas = reglas;
    }

    @Override
    public List<AuditView> listar(Long companyId, AuditQuery consulta, int pagina) {
        return auditoria.deEmpresa(companyId, filtro(consulta == null ? AuditQuery.TODO : consulta),
                        Math.max(pagina, 0), TAMANO_PAGINA).stream()
                .map(AuditTrailService::vista)
                .toList();
    }

    /** Las fechas son días de la empresa: «hasta» incluye todo ese día. */
    private AuditLog.Filtro filtro(AuditQuery c) {
        String accion = c.action() == null || c.action().isBlank() ? null : c.action().trim().toUpperCase(Locale.ROOT);
        if (accion != null && !CODIGO_DE_ACCION.matcher(accion).matches()) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        LocalDate desde = c.from();
        LocalDate hasta = c.to();
        if (desde != null && hasta != null && (hasta.isBefore(desde) || hasta.isAfter(desde.plusMonths(MESES_MAXIMOS)))) {
            throw new DomainException(CoreError.HISTORIAL_FILTRO_NO_VALIDO);
        }
        Instant inicio = desde == null ? null : reglas.inicioDe(desde);
        Instant fin = hasta == null ? null : reglas.finDe(hasta);
        return new AuditLog.Filtro(accion, c.employeeId(), inicio, fin);
    }

    private static AuditView vista(AuditEntry e) {
        Map<String, ChangeView> cambios = new LinkedHashMap<>();
        e.cambios().forEach((campo, c) -> cambios.put(campo, new ChangeView(c.antes(), c.despues())));
        return new AuditView(e.id(), e.creadoEn(), e.actor().tipo(), e.actor().nombre(), e.accion(), e.entidad(),
                e.entidadId(), e.employeeId(), cambios);
    }
}
