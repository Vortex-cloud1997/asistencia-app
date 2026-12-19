package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Una corrección de marcación: agregar una marca manual (olvidó marcar) o anular una (marcó por error). Nada se edita
 * ni se borra: la manual es una marca nueva y la anulada queda tachada, las dos con su motivo.
 *
 * <p>Solo se corrigen días del mes en curso: lo de meses anteriores ya pudo pagarse en la nómina. La marca manual vale
 * como una real (si dice 08:20, es atraso).
 *
 * @param marcacionId    la que se anula, o la manual que se creó
 * @param tipo           de la marca manual (lo elige la ADMIN; null al anular)
 * @param fechaHora      de la marca manual (null al anular)
 * @param autocorreccion la persona que la registró es el mismo empleado (y era la única ADMIN)
 */
public record PunchCorrection(Long id, Long companyId, Long employeeId, Action accion, Long marcacionId, PunchType tipo,
                              Instant fechaHora, Reason motivo, String nota, Status estado, Origin origen,
                              Long registradoPor, Long aprobadoPor, Instant aprobadoEn, boolean autocorreccion,
                              Instant creadoEn) {

    public static final int NOTA_MAXIMA = 200;

    /**
     * La ADMIN agrega una marca que faltó: queda aprobada en el acto.
     *
     * @param trabajaba ¿trabajaba en la empresa ese día?
     */
    public static PunchCorrection agregarDesdePanel(Long companyId, Long employeeId, PunchType tipo, Instant fechaHora,
                                                    Reason motivo, String nota, Long administradora,
                                                    boolean autocorreccion, boolean trabajaba, Instant ahora,
                                                    ZoneId zona) {
        if (tipo == null || fechaHora == null || fechaHora.isAfter(ahora)) {
            throw new DomainException(CoreError.CORRECCION_NO_VALIDA);   // sin tipo, sin hora o a futuro
        }
        exigirMesEnCurso(fechaHora, ahora, zona);
        if (!trabajaba) {
            throw new DomainException(CoreError.CORRECCION_FUERA_DEL_EMPLEO);
        }
        return new PunchCorrection(null, companyId, employeeId, Action.AGREGAR, null, tipo, fechaHora, exigir(motivo),
                limpia(nota), Status.APROBADO, Origin.PANEL, administradora, administradora, ahora, autocorreccion,
                ahora);
    }

    /**
     * La ADMIN anula una marca (marcó por error, doble marcado): queda aprobada en el acto.
     *
     * @param marcadaEn cuándo se hizo la marca que se anula
     */
    public static PunchCorrection anularDesdePanel(Long companyId, Long employeeId, Long marcacionId, Instant marcadaEn,
                                                   Reason motivo, String nota, Long administradora,
                                                   boolean autocorreccion, Instant ahora, ZoneId zona) {
        exigirMesEnCurso(marcadaEn, ahora, zona);
        return new PunchCorrection(null, companyId, employeeId, Action.ANULAR, marcacionId, null, null, exigir(motivo),
                limpia(nota), Status.APROBADO, Origin.PANEL, administradora, administradora, ahora, autocorreccion,
                ahora);
    }

    /** La misma corrección, ya con la marca manual que creó. */
    public PunchCorrection conMarcacion(Long nuevaMarcacion) {
        return new PunchCorrection(id, companyId, employeeId, accion, nuevaMarcacion, tipo, fechaHora, motivo, nota,
                estado, origen, registradoPor, aprobadoPor, aprobadoEn, autocorreccion, creadoEn);
    }

    private static void exigirMesEnCurso(Instant momento, Instant ahora, ZoneId zona) {
        LocalDate dia = LocalDate.ofInstant(momento, zona);
        LocalDate hoy = LocalDate.ofInstant(ahora, zona);
        if (dia.isAfter(hoy) || dia.isBefore(hoy.withDayOfMonth(1))) {
            throw new DomainException(CoreError.CORRECCION_FUERA_DEL_MES);
        }
    }

    private static Reason exigir(Reason motivo) {
        if (motivo == null) {
            throw new DomainException(CoreError.CORRECCION_NO_VALIDA);
        }
        return motivo;
    }

    private static String limpia(String nota) {
        String limpia = nota == null || nota.isBlank() ? null : nota.strip();
        if (limpia != null && limpia.length() > NOTA_MAXIMA) {
            throw new DomainException(CoreError.CORRECCION_NO_VALIDA);
        }
        return limpia;
    }

    public enum Action {
        AGREGAR,
        ANULAR
    }

    public enum Reason {
        /** Olvidó marcar. */
        OLVIDO,
        /** Falla del sistema o del internet. */
        FALLA_SISTEMA,
        /** Marcó por error (por ejemplo, dos veces seguidas). */
        MARCO_POR_ERROR,
        OTRO
    }

    /** SOLICITADO y RECHAZADO quedan para la app (el empleado la pide, su jefe decide). */
    public enum Status {
        SOLICITADO,
        APROBADO,
        RECHAZADO
    }

    public enum Origin {
        PANEL,
        APP
    }
}
