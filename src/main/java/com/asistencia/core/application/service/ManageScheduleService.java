package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.ManageScheduleUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.WorkScheduleRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class ManageScheduleService implements ManageScheduleUseCase {

    private final WorkScheduleRepository horarios;
    private final AuditLog auditoria;
    private final AttendanceRules reglas;
    private final Clock reloj;

    public ManageScheduleService(WorkScheduleRepository horarios, AuditLog auditoria, AttendanceRules reglas,
                                 Clock reloj) {
        this.horarios = horarios;
        this.auditoria = auditoria;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Override
    public ScheduleOverview ver(Long companyId) {
        LocalDate hoy = hoy();
        return new ScheduleOverview(horarios.vigenteEl(companyId, hoy).map(ManageScheduleService::vista).orElse(null),
                horarios.posterioresA(companyId, hoy).stream().map(ManageScheduleService::vista).toList(), hoy);
    }

    @Override
    @Transactional
    public ScheduleView programar(Long companyId, ScheduleRequest pedido, Actor quien, String ip) {
        if (pedido == null) {
            throw new DomainException(CoreError.HORARIO_NO_VALIDO);
        }
        LocalDate hoy = hoy();
        WorkSchedule nuevo = WorkSchedule.nuevo(companyId, pedido.from(), pedido.toleranceMinutes(),
                dias(pedido.days()), hoy);
        horarios.bloquearEmpresa(companyId);   // dos cambios a la vez van en fila

        // Se compara con la versión que reemplaza (misma fecha) o, si no, con la que regiría ese día
        Optional<WorkSchedule> reemplazada = horarios.conFecha(companyId, nuevo.vigenteDesde());
        WorkSchedule antes = reemplazada.or(() -> horarios.vigenteEl(companyId, nuevo.vigenteDesde())).orElse(null);
        Map<String, AuditEntry.Change> cambios = nuevo.diferenciasCon(antes);
        if (cambios.isEmpty()) {
            return vista(antes);   // idéntica a la que ya regía o estaba programada
        }
        WorkSchedule guardado = horarios.guardar(nuevo);
        Map<String, AuditEntry.Change> conFecha = new LinkedHashMap<>();
        conFecha.put("from", new AuditEntry.Change(reemplazada.map(h -> h.vigenteDesde().toString()).orElse(null),
                nuevo.vigenteDesde().toString()));
        conFecha.putAll(cambios);
        auditoria.registrar(AuditEntry.nueva(companyId, quien, CoreAuditAction.SCHEDULE_SAVED, guardado.id(),
                null, conFecha, ip, reloj.instant()));
        return vista(guardado);
    }

    @Override
    @Transactional
    public void cancelar(Long companyId, Long scheduleId, Actor quien, String ip) {
        horarios.bloquearEmpresa(companyId);
        WorkSchedule horario = horarios.deLaEmpresa(companyId, scheduleId)
                .orElseThrow(() -> new DomainException(CoreError.HORARIO_NO_ENCONTRADO));
        if (horario.empezo(hoy())) {
            throw new DomainException(CoreError.HORARIO_YA_EMPEZO);
        }
        horarios.borrar(horario.id());
        auditoria.registrar(AuditEntry.nueva(companyId, quien, CoreAuditAction.SCHEDULE_CANCELLED, horario.id(),
                null, horario.comoCancelada(), ip, reloj.instant()));
    }

    /** Un día repetido o incompleto no es un horario válido. */
    private static Map<DayOfWeek, WorkHours> dias(List<DayHours> dias) {
        if (dias == null) {
            throw new DomainException(CoreError.HORARIO_NO_VALIDO);
        }
        Map<DayOfWeek, WorkHours> porDia = new EnumMap<>(DayOfWeek.class);
        for (DayHours d : dias) {
            if (d == null || d.day() == null || porDia.put(d.day(), new WorkHours(d.start(), d.end())) != null) {
                throw new DomainException(CoreError.HORARIO_NO_VALIDO);
            }
        }
        return porDia;
    }

    private static ScheduleView vista(WorkSchedule h) {
        return new ScheduleView(h.id(), h.vigenteDesde(), h.toleranciaMin(), h.dias().entrySet().stream()
                .map(e -> new DayHours(e.getKey(), e.getValue().entrada(), e.getValue().salida()))
                .toList());
    }

    private LocalDate hoy() {
        return reglas.diaDe(reloj.instant());
    }
}
