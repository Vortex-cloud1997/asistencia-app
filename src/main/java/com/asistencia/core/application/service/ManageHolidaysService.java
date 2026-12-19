package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.ManageHolidaysUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.HolidayRepository;
import com.asistencia.core.application.port.out.HolidayTemplateRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.Holiday;
import com.asistencia.core.domain.model.HolidayTemplate;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class ManageHolidaysService implements ManageHolidaysUseCase {

    private final HolidayRepository feriados;
    private final HolidayTemplateRepository plantillas;
    private final CompanyRepository empresas;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageHolidaysService(HolidayRepository feriados, HolidayTemplateRepository plantillas,
                                 CompanyRepository empresas, AuditLog auditoria, Clock reloj) {
        this.feriados = feriados;
        this.empresas = empresas;
        this.plantillas = plantillas;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public HolidayYear delAnio(Long companyId, int anio) {
        exigirAnioValido(anio);
        return new HolidayYear(anio, feriados.delAnio(companyId, anio).stream().map(ManageHolidaysService::vista).toList(),
                plantillas.delAnio(anio).isPresent());
    }

    @Override
    @Transactional
    public HolidayView agregar(Long companyId, LocalDate fecha, String nombre, Actor quien, String ip) {
        Holiday nuevo = Holiday.manual(companyId, fecha, nombre);
        empresas.lock(companyId);   // en fila: dos personas no ven «libre» la misma fecha a la vez
        exigirFechaLibre(companyId, nuevo.fecha(), null);
        Holiday guardado = feriados.guardar(nuevo, reloj.instant());
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("date", Change.nuevo(guardado.fecha().toString()));
        cambios.put("name", Change.nuevo(guardado.nombre()));
        auditar(companyId, quien, ip, CoreAuditAction.HOLIDAY_ADDED, guardado.id(), cambios);
        return vista(guardado);
    }

    @Override
    @Transactional
    public HolidayView cambiar(Long companyId, Long holidayId, LocalDate fecha, String nombre, Actor quien,
                               String ip) {
        Holiday actual = deLaEmpresa(companyId, holidayId);
        Holiday cambiado = actual.cambiado(fecha, nombre);
        if (cambiado == actual) {
            return vista(actual);   // nada que guardar ni que auditar
        }
        empresas.lock(companyId);
        exigirFechaLibre(companyId, cambiado.fecha(), actual.id());
        Holiday guardado = feriados.guardar(cambiado, reloj.instant());
        Map<String, Change> cambios = new LinkedHashMap<>();
        if (!actual.fecha().equals(guardado.fecha())) {
            cambios.put("date", new Change(actual.fecha().toString(), guardado.fecha().toString()));
        }
        if (!actual.nombre().equals(guardado.nombre())) {
            cambios.put("name", new Change(actual.nombre(), guardado.nombre()));
        }
        auditar(companyId, quien, ip, CoreAuditAction.HOLIDAY_UPDATED, guardado.id(), cambios);
        return vista(guardado);
    }

    @Override
    @Transactional
    public void quitar(Long companyId, Long holidayId, Actor quien, String ip) {
        Holiday feriado = deLaEmpresa(companyId, holidayId);
        feriados.borrar(feriado.id());
        Map<String, Change> cambios = new LinkedHashMap<>();
        cambios.put("date", Change.quitado(feriado.fecha().toString()));
        cambios.put("name", Change.quitado(feriado.nombre()));
        auditar(companyId, quien, ip, CoreAuditAction.HOLIDAY_REMOVED, feriado.id(), cambios);
    }

    @Override
    @Transactional
    public ImportResult importar(Long companyId, int anio, Actor quien, String ip) {
        exigirAnioValido(anio);
        HolidayTemplate plantilla = plantillas.delAnio(anio)
                .orElseThrow(() -> new DomainException(CoreError.PLANTILLA_DE_FERIADOS_NO_ENCONTRADA));
        // En fila: si dos personas la cargan a la vez, la segunda espera y ve que las fechas ya están
        empresas.lock(companyId);
        Set<LocalDate> ocupadas = feriados.delAnio(companyId, anio).stream().map(Holiday::fecha)
                .collect(Collectors.toSet());
        List<HolidayTemplate.Entry> nuevas = plantilla.entradas().stream()
                .filter(e -> !ocupadas.contains(e.fecha()))
                .toList();
        nuevas.forEach(e -> feriados.guardar(Holiday.dePlantilla(companyId, e), reloj.instant()));
        ImportResult resultado = new ImportResult(nuevas.size(), plantilla.entradas().size() - nuevas.size());
        if (!nuevas.isEmpty()) {   // si ya los tenía todos, no cambió nada
            Map<String, Change> cambios = new LinkedHashMap<>();
            cambios.put("year", Change.nuevo(anio));
            cambios.put("added", Change.nuevo(resultado.added()));
            auditar(companyId, quien, ip, CoreAuditAction.HOLIDAYS_IMPORTED, companyId, cambios);
        }
        return resultado;
    }

    private Holiday deLaEmpresa(Long companyId, Long holidayId) {
        return feriados.deLaEmpresa(companyId, holidayId == null ? -1L : holidayId)
                .orElseThrow(() -> new DomainException(CoreError.FERIADO_NO_ENCONTRADO));
    }

    private void exigirFechaLibre(Long companyId, LocalDate fecha, Long salvoFeriado) {
        Optional<Holiday> otro = feriados.enFecha(companyId, fecha);
        if (otro.isPresent() && !otro.get().id().equals(salvoFeriado)) {
            throw new DomainException(CoreError.FERIADO_YA_EXISTE);
        }
    }

    private static void exigirAnioValido(int anio) {
        if (anio < Holiday.ANIO_MINIMO || anio > Holiday.ANIO_MAXIMO) {
            throw new DomainException(CoreError.FERIADO_NO_VALIDO);
        }
    }

    private void auditar(Long companyId, Actor quien, String ip, CoreAuditAction accion, Long entidadId,
                         Map<String, Change> cambios) {
        auditoria.registrar(AuditEntry.nueva(companyId, quien, accion, entidadId, null, cambios, ip, reloj.instant()));
    }

    private static HolidayView vista(Holiday h) {
        return new HolidayView(h.id(), h.fecha(), h.nombre(), h.origen());
    }
}
