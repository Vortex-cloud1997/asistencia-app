package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * La historia laboral de una persona en la empresa: sus períodos, del más antiguo al más reciente, sin cruces y
 * con como mucho uno abierto. Aquí viven las reglas de alta, baja y reingreso; el caso de uso solo guarda.
 */
public record EmploymentHistory(List<EmploymentPeriod> periodos) {

    /** Un ingreso (o reingreso) puede registrarse con hasta un año de atraso… */
    public static final int DIAS_ATRAS_MAXIMOS = 366;
    /** …o con anticipación: alguien que empieza el lunes se da de alta el viernes. */
    public static final int DIAS_ADELANTE_MAXIMOS = 60;

    public EmploymentHistory {
        periodos = periodos.stream().sorted(Comparator.comparing(EmploymentPeriod::desde)).toList();
    }

    /** El primer período de alguien nuevo. */
    public static EmploymentPeriod ingreso(Long companyId, Long employeeId, LocalDate desde, LocalDate hoy) {
        exigirInicioEnRango(desde, hoy);
        return new EmploymentPeriod(null, companyId, employeeId, desde, null);
    }

    public Optional<EmploymentPeriod> abierto() {
        return periodos.stream().filter(EmploymentPeriod::abierto).findFirst();
    }

    public Optional<EmploymentPeriod> ultimo() {
        return periodos.isEmpty() ? Optional.empty() : Optional.of(periodos.getLast());
    }

    /** ¿Un mismo período cubre todo el rango? (un permiso no puede abarcar el tiempo en que no trabajaba) */
    public boolean trabajoEntre(LocalDate desde, LocalDate hasta) {
        return periodos.stream().anyMatch(p -> p.contiene(desde) && p.contiene(hasta));
    }

    /** ¿Trabajaba en la empresa ese día? */
    public boolean trabajaba(LocalDate dia) {
        return periodos.stream().anyMatch(p -> p.contiene(dia));
    }

    /**
     * La baja: cierra el período abierto ese día (incluido: fue su último día). No puede ser futura ni anterior a
     * su ingreso.
     */
    public EmploymentPeriod baja(LocalDate fin, LocalDate hoy) {
        EmploymentPeriod actual = abierto().orElseThrow(() -> new DomainException(CoreError.EMPLEADO_YA_DE_BAJA));
        if (fin == null || fin.isAfter(hoy) || fin.isBefore(actual.desde())) {
            throw new DomainException(CoreError.FECHA_DE_BAJA_NO_VALIDA);
        }
        return actual.cerradoEl(fin);
    }

    /**
     * El reingreso. Si vuelve al día siguiente de su baja (o antes), no hubo hueco: se reabre el mismo período, como
     * si la baja no hubiera pasado (sirve para corregir una baja por error). Si no, empieza un período nuevo.
     */
    public EmploymentPeriod reingreso(Long companyId, Long employeeId, LocalDate desde, LocalDate hoy) {
        if (abierto().isPresent()) {
            throw new DomainException(CoreError.EMPLEADO_YA_ACTIVO);
        }
        exigirInicioEnRango(desde, hoy);
        Optional<EmploymentPeriod> anterior = ultimo();
        if (anterior.isPresent()) {
            EmploymentPeriod ultimo = anterior.get();
            if (desde.isBefore(ultimo.desde())) {
                throw new DomainException(CoreError.FECHA_DE_INGRESO_NO_VALIDA);
            }
            if (!desde.isAfter(ultimo.hasta().plusDays(1))) {
                return ultimo.reabierto();
            }
        }
        return new EmploymentPeriod(null, companyId, employeeId, desde, null);
    }

    public Optional<EmploymentPeriod> porId(Long periodoId) {
        return periodos.stream().filter(p -> p.id() != null && p.id().equals(periodoId)).findFirst();
    }

    /**
     * Corrige las fechas de un período (un error al escribir el ingreso o la baja). El abierto sigue abierto: para
     * cerrarlo está la baja. La corrección no puede contradecir lo que ya pasó:
     * <ul>
     *   <li>no se cruza ni queda pegado a otro período (pegados serían uno solo);</li>
     *   <li>las jornadas que estaban dentro siguen dentro. Una jornada es del día de su ENTRADA: la SALIDA de
     *       madrugada de un turno nocturno del último día no lo impide;</li>
     *   <li>los permisos aprobados que estaban dentro siguen dentro.</li>
     * </ul>
     *
     * @param diasConJornada el día (de la ENTRADA) de cada jornada de la persona cerca de esas fechas
     * @param permisos       sus permisos aprobados
     */
    public EmploymentPeriod correccion(Long periodoId, LocalDate desde, LocalDate hasta, LocalDate hoy,
                                       Set<LocalDate> diasConJornada, List<LeaveRequest> permisos) {
        EmploymentPeriod actual = porId(periodoId)
                .orElseThrow(() -> new DomainException(CoreError.PERIODO_LABORAL_NO_ENCONTRADO));
        exigirInicioEnRango(desde, hoy);
        if (actual.abierto() != (hasta == null) || hasta != null && (hasta.isAfter(hoy) || hasta.isBefore(desde))) {
            throw new DomainException(CoreError.FECHA_DE_BAJA_NO_VALIDA);
        }
        EmploymentPeriod corregido = actual.conFechas(desde, hasta);
        boolean choca = periodos.stream()
                .filter(p -> !p.id().equals(periodoId))
                .anyMatch(p -> seTocan(corregido, p));
        if (choca) {
            throw new DomainException(CoreError.PERIODO_LABORAL_SE_CRUZA);
        }
        if (diasConJornada.stream().anyMatch(dia -> actual.contiene(dia) && !corregido.contiene(dia))) {
            throw new DomainException(CoreError.PERIODO_LABORAL_DEJA_MARCAS);
        }
        boolean dejaPermiso = permisos.stream()
                .filter(p -> p.estado() == LeaveRequest.LeaveStatus.APROBADO)
                .anyMatch(p -> actual.contiene(p.desde()) && actual.contiene(p.hasta())
                        && !(corregido.contiene(p.desde()) && corregido.contiene(p.hasta())));
        if (dejaPermiso) {
            throw new DomainException(CoreError.PERIODO_LABORAL_DEJA_PERMISOS);
        }
        return corregido;
    }

    /** ¿Se cruzan o quedan pegados (uno termina el día antes de que empiece el otro)? */
    private static boolean seTocan(EmploymentPeriod a, EmploymentPeriod b) {
        boolean aAntesDeB = a.hasta() != null && a.hasta().plusDays(1).isBefore(b.desde());
        boolean bAntesDeA = b.hasta() != null && b.hasta().plusDays(1).isBefore(a.desde());
        return !aAntesDeB && !bAntesDeA;
    }

    private static void exigirInicioEnRango(LocalDate desde, LocalDate hoy) {
        if (desde == null || desde.isBefore(hoy.minusDays(DIAS_ATRAS_MAXIMOS))
                || desde.isAfter(hoy.plusDays(DIAS_ADELANTE_MAXIMOS))) {
            throw new DomainException(CoreError.FECHA_DE_INGRESO_NO_VALIDA);
        }
    }
}
