package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Un permiso (justificación) por días completos. Solo uno APROBADO hace que esos días no sean ausencia. Nunca se
 * borra: anularlo cambia su estado y queda quién y cuándo.
 *
 * @param registradoPor quien lo cargó (la ADMIN; con la app, el propio empleado)
 * @param observacion   opcional y breve; nunca datos médicos (el certificado lo guarda RR. HH., no el sistema)
 */
public record LeaveRequest(Long id, Long companyId, Long employeeId, LeaveType tipo, LocalDate desde, LocalDate hasta,
                           LeaveStatus estado, LeaveOrigin origen, Long registradoPor, Long aprobadoPor,
                           Instant aprobadoEn, Long anuladoPor, Instant anuladoEn, String observacion,
                           Instant creadoEn) {

    public static final int DIAS_MAXIMOS = 366;
    public static final int OBSERVACION_MAXIMA = 200;

    /** Desde el panel, la ADMIN decide: queda aprobado en el acto. */
    public static LeaveRequest aprobadoDesdePanel(Long companyId, Long employeeId, LeaveType tipo, LocalDate desde,
                                                  LocalDate hasta, String observacion, Long administradora,
                                                  Instant ahora) {
        String nota = observacion == null || observacion.isBlank() ? null : observacion.strip();
        boolean valido = tipo != null && desde != null && hasta != null && !hasta.isBefore(desde)
                && ChronoUnit.DAYS.between(desde, hasta) < DIAS_MAXIMOS
                && (nota == null || nota.length() <= OBSERVACION_MAXIMA);
        if (!valido) {
            throw new DomainException(CoreError.PERMISO_NO_VALIDO);
        }
        return new LeaveRequest(null, companyId, employeeId, tipo, desde, hasta, LeaveStatus.APROBADO,
                LeaveOrigin.PANEL, administradora, administradora, ahora, null, null, nota, ahora);
    }

    /** Solo un permiso aprobado se puede anular (uno solicitado se rechaza, cuando exista la app). */
    public LeaveRequest anulado(Long administradora, Instant ahora) {
        if (estado != LeaveStatus.APROBADO) {
            throw new DomainException(CoreError.PERMISO_YA_ANULADO);
        }
        return new LeaveRequest(id, companyId, employeeId, tipo, desde, hasta, LeaveStatus.ANULADO, origen,
                registradoPor, aprobadoPor, aprobadoEn, administradora, ahora, observacion, creadoEn);
    }

    /** ¿Justifica ese día? */
    public boolean justifica(LocalDate dia) {
        return estado == LeaveStatus.APROBADO && !dia.isBefore(desde) && !dia.isAfter(hasta);
    }

    /** Dos permisos aprobados del mismo empleado no pueden cubrir el mismo día. */
    public boolean seCruzaCon(LeaveRequest otro) {
        return estado == LeaveStatus.APROBADO && otro.estado == LeaveStatus.APROBADO
                && !desde.isAfter(otro.hasta) && !otro.desde.isAfter(hasta);
    }

    public enum LeaveType {
        VACACIONES,
        PERMISO_MEDICO,
        CALAMIDAD,
        MATERNIDAD,
        PATERNIDAD,
        OTRO
    }

    /** SOLICITADO y RECHAZADO quedan para la app (el empleado pide, su jefe decide). */
    public enum LeaveStatus {
        SOLICITADO,
        APROBADO,
        RECHAZADO,
        ANULADO
    }

    public enum LeaveOrigin {
        PANEL,
        APP
    }
}
