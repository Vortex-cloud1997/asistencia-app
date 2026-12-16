package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Una versión del horario de la empresa: rige desde {@code vigenteDesde} hasta que empieza la siguiente.
 * Nunca se aplica hacia atrás: el pasado se calcula con la versión que regía ese día.
 *
 * @param toleranciaMin minutos de gracia: el atraso se cuenta desde que termina (entrada 08:00, tolerancia 5,
 *                      marca 08:06 → 1 min). 0 = estricto
 * @param dias          solo los días que se trabajan; un día que no está no genera atraso
 */
public record WorkSchedule(Long id, Long companyId, LocalDate vigenteDesde, int toleranciaMin,
                           Map<DayOfWeek, WorkHours> dias) {

    public static final int TOLERANCIA_MAXIMA = 120;

    public WorkSchedule {
        boolean valido = vigenteDesde != null && toleranciaMin >= 0 && toleranciaMin <= TOLERANCIA_MAXIMA
                && dias != null && !dias.isEmpty()
                && dias.values().stream().allMatch(h -> h != null && h.entrada() != null && h.salida() != null
                        && !h.entrada().equals(h.salida()));
        if (!valido) {
            throw new DomainException(CoreError.HORARIO_NO_VALIDO);
        }
        dias = Collections.unmodifiableMap(new EnumMap<>(dias));
    }

    /** Una versión nueva rige desde hoy o una fecha futura: el pasado no se cambia. */
    public static WorkSchedule nuevo(Long companyId, LocalDate desde, Integer toleranciaMin,
                                     Map<DayOfWeek, WorkHours> dias, LocalDate hoy) {
        if (desde == null || toleranciaMin == null || dias == null) {
            throw new DomainException(CoreError.HORARIO_NO_VALIDO);
        }
        if (desde.isBefore(hoy)) {
            throw new DomainException(CoreError.HORARIO_FECHA_PASADA);
        }
        return new WorkSchedule(null, companyId, desde, toleranciaMin, dias);
    }

    /** Ya rige (o empezó hoy). Una versión de antes de hoy no se toca; una de hoy se puede reemplazar. */
    public boolean empezoAntesDe(LocalDate hoy) {
        return vigenteDesde.isBefore(hoy);
    }

    public boolean empezo(LocalDate hoy) {
        return !vigenteDesde.isAfter(hoy);
    }

    /**
     * Minutos de atraso de una primera ENTRADA (en la hora local de la empresa). null si ese día no se trabaja.
     * Se cuentan minutos enteros: 08:05:59 con límite 08:05 todavía es 0.
     */
    public Integer minutosDeAtraso(LocalDateTime entradaLocal) {
        WorkHours horas = dias.get(entradaLocal.getDayOfWeek());
        if (horas == null) {
            return null;
        }
        LocalDateTime limite = entradaLocal.toLocalDate().atTime(horas.entrada()).plusMinutes(toleranciaMin);
        long tarde = ChronoUnit.MINUTES.between(limite, entradaLocal.truncatedTo(ChronoUnit.MINUTES));
        return (int) Math.max(0, tarde);
    }

    /**
     * Lo que cambia respecto de otra versión (la que reemplaza o la que regía antes); {@code otra} null = no había.
     * Claves en el orden del panel: toleranceMinutes y los días (monday … sunday) como «08:00–17:00» o null.
     */
    public Map<String, AuditEntry.Change> diferenciasCon(WorkSchedule otra) {
        Map<String, AuditEntry.Change> cambios = new LinkedHashMap<>();
        anotar(cambios, "toleranceMinutes", otra == null ? null : otra.toleranciaMin, toleranciaMin);
        for (DayOfWeek dia : DayOfWeek.values()) {
            anotar(cambios, dia.name().toLowerCase(), otra == null ? null : texto(otra.dias.get(dia)),
                    texto(dias.get(dia)));
        }
        return cambios;
    }

    /** Todo lo que tenía, como «antes» (para auditar una versión cancelada). */
    public Map<String, AuditEntry.Change> comoCancelada() {
        Map<String, AuditEntry.Change> cambios = new LinkedHashMap<>();
        cambios.put("from", new AuditEntry.Change(vigenteDesde.toString(), null));
        cambios.put("toleranceMinutes", new AuditEntry.Change(toleranciaMin, null));
        for (DayOfWeek dia : DayOfWeek.values()) {
            if (dias.containsKey(dia)) {
                cambios.put(dia.name().toLowerCase(), new AuditEntry.Change(texto(dias.get(dia)), null));
            }
        }
        return cambios;
    }

    private static String texto(WorkHours horas) {
        return horas == null ? null : horas.entrada() + "–" + horas.salida();
    }

    private static void anotar(Map<String, AuditEntry.Change> cambios, String campo, Object antes, Object despues) {
        if (!Objects.equals(antes, despues)) {
            cambios.put(campo, new AuditEntry.Change(antes, despues));
        }
    }

    /** @param salida informativa por ahora (se usará con las horas extras); puede ser del día siguiente */
    public record WorkHours(LocalTime entrada, LocalTime salida) {
    }
}
