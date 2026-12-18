package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.HolidayTemplateUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.HolidayTemplateRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.HolidayTemplate;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class HolidayTemplateService implements HolidayTemplateUseCase {

    private final HolidayTemplateRepository plantillas;
    private final AuditLog auditoria;
    private final Clock reloj;

    public HolidayTemplateService(HolidayTemplateRepository plantillas, AuditLog auditoria, Clock reloj) {
        this.plantillas = plantillas;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public List<TemplateEntry> ver(int anio) {
        return plantillas.delAnio(anio).map(HolidayTemplateService::vista).orElse(List.of());
    }

    @Override
    @Transactional
    public List<TemplateEntry> reemplazar(int anio, List<TemplateEntry> entradas, Actor quien, String ip) {
        if (entradas == null) {
            throw new DomainException(CoreError.PLANTILLA_DE_FERIADOS_NO_VALIDA);
        }
        HolidayTemplate nueva = new HolidayTemplate(anio, entradas.stream()
                .map(e -> e == null ? null : new HolidayTemplate.Entry(e.date(), e.name()))
                .toList());
        int antes = plantillas.delAnio(anio).map(p -> p.entradas().size()).orElse(0);
        plantillas.reemplazar(nueva);
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("year", Change.nuevo(anio));
        cambios.put("count", new Change(antes, nueva.entradas().size()));
        // Global: sin empresa (no aparece en el historial de ninguna)
        auditoria.registrar(AuditEntry.nueva(null, quien, CoreAuditAction.HOLIDAY_TEMPLATE_REPLACED, null, null,
                cambios, ip, reloj.instant()));
        return vista(nueva);
    }

    private static List<TemplateEntry> vista(HolidayTemplate p) {
        return p.entradas().stream().map(e -> new TemplateEntry(e.fecha(), e.nombre())).toList();
    }
}
