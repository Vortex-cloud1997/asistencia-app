package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.DayStatus;
import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.EmploymentPeriod;
import com.asistencia.core.domain.model.LeaveRequest;
import com.asistencia.core.domain.model.LeaveRequest.LeaveType;
import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
import com.asistencia.core.domain.service.AttendanceSummarizer.DayResult;
import com.asistencia.core.domain.service.AttendanceSummarizer.Person;
import com.asistencia.core.domain.service.AttendanceSummarizer.Summary;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AttendanceSummarizerTest {

    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
    private static final AttendanceSummarizer RESUMEN = new AttendanceSummarizer(Duration.ofHours(2), ZONA);

    /** Lunes 14 de diciembre de 2026 a viernes 18. */
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);
    private static final List<LocalDate> SEMANA = LUNES.datesUntil(LUNES.plusDays(5)).toList();

    /** Lunes a viernes 08:00–17:00 con 5 minutos de gracia. */
    private static final WorkSchedule HORARIO = horario();

    private static WorkSchedule horario() {
        Map<DayOfWeek, WorkHours> dias = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek d : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY)) {
            dias.put(d, new WorkHours(LocalTime.of(8, 0), LocalTime.of(17, 0)));
        }
        return new WorkSchedule(1L, 1L, LUNES.minusMonths(1), 5, dias);
    }

    private static Instant a(LocalDate dia, int hora, int minuto) {
        return dia.atTime(hora, minuto).atZone(ZONA).toInstant();
    }

    /** Trabaja desde un mes antes, sin permisos. */
    private static Person persona(long id, boolean controlado) {
        return persona(id, controlado, LUNES.minusDays(30), null, List.of());
    }

    private static Person persona(long id, boolean controlado, LocalDate desde, LocalDate hasta,
                                  List<LeaveRequest> permisos) {
        return new Person(id, controlado, new EmploymentHistory(List.of(new EmploymentPeriod(1L, 1L, id, desde, hasta))),
                permisos);
    }

    private static PunchTime entrada(LocalDate dia, int hora, int minuto) {
        return new PunchTime(PunchType.ENTRADA, a(dia, hora, minuto));
    }

    private static PunchTime salida(LocalDate dia, int hora, int minuto) {
        return new PunchTime(PunchType.SALIDA, a(dia, hora, minuto));
    }

    @Test
    void lasNovedadesSumanAsistioMasAusenciasYAtrasosSoloEnDiasAsistidos() {
        List<PunchTime> marcas = List.of(
                entrada(LUNES, 7, 55), salida(LUNES, 17, 0),                   // a tiempo, 9 h 5 min
                entrada(LUNES.plusDays(1), 8, 20), salida(LUNES.plusDays(1), 17, 0),   // 15 min tarde (gracia 5)
                entrada(LUNES.plusDays(3), 8, 6));                              // 1 min tarde y sin salida
        // El miércoles y el viernes no marcó; consulta el sábado
        Summary s = RESUMEN.resumir(persona(1L, true), SEMANA, d -> HORARIO, Set.of(), marcas,
                a(LUNES.plusDays(5), 10, 0));

        assertEquals(Integer.valueOf(5), s.workingDays());
        assertEquals(Integer.valueOf(3), s.attendedDays());
        assertEquals(Integer.valueOf(2), s.absentDays());
        assertEquals(Integer.valueOf(0), s.justifiedDays());
        assertEquals(Integer.valueOf(0), s.pendingDays());
        assertEquals(s.workingDays(), s.attendedDays() + s.justifiedDays() + s.absentDays() + s.pendingDays());
        assertEquals(2, s.lateCount());
        assertEquals(16, s.lateMinutes());
        assertEquals(1, s.incompleteWorkdays());
        assertEquals(9 * 60 + 5 + 8 * 60 + 40, s.workedMinutes());
    }

    @Test
    void elDetalleDiaPorDiaEsLaFuenteDeLosTotales() {
        // Lo que ve el empleado en su app (cada día) y lo que ve RR. HH. (los totales) salen de lo mismo
        List<PunchTime> marcas = List.of(entrada(LUNES, 7, 55), entrada(LUNES.plusDays(1), 8, 20));
        Instant sabado = a(LUNES.plusDays(5), 10, 0);
        List<DayResult> dias = RESUMEN.clasificarDias(persona(1L, true), SEMANA, d -> HORARIO, Set.of(), marcas,
                sabado);
        Summary s = RESUMEN.resumir(persona(1L, true), SEMANA, d -> HORARIO, Set.of(), marcas, sabado);

        assertEquals(List.of(DayStatus.ASISTIO, DayStatus.ASISTIO, DayStatus.AUSENTE, DayStatus.AUSENTE,
                DayStatus.AUSENTE), dias.stream().map(DayResult::estado).toList());
        assertEquals(Integer.valueOf(0), dias.get(0).minutosTarde());   // a tiempo
        assertEquals(Integer.valueOf(15), dias.get(1).minutosTarde());
        assertNull(dias.get(2).minutosTarde());                           // sin marcas no hay atraso
        assertEquals(s.absentDays().intValue(), dias.stream().filter(d -> d.estado() == DayStatus.AUSENTE).count());
        assertEquals(s.lateMinutes(), dias.stream().mapToInt(d -> d.minutosTarde() == null ? 0 : d.minutosTarde())
                .sum());
    }

    @Test
    void quienNuncaMarcoAcumulaAusenciasDesdeSuIngresoYNadaDespuesDeSuBaja() {
        // Entró el martes y salió el jueves (su último día): el lunes y el viernes no cuentan
        Person corta = persona(2L, true, LUNES.plusDays(1), LUNES.plusDays(3), List.of());
        Summary s = RESUMEN.resumir(corta, SEMANA, d -> HORARIO, Set.of(), List.of(), a(LUNES.plusDays(5), 10, 0));
        assertEquals(Integer.valueOf(3), s.workingDays());
        assertEquals(Integer.valueOf(3), s.absentDays());
    }

    @Test
    void elFeriadoYElPermisoNoSonAusenciaYMarcarEnDescansoVaAparte() {
        LeaveRequest vacaciones = LeaveRequest.aprobadoDesdePanel(1L, 1L, LeaveType.VACACIONES, LUNES.plusDays(3),
                LUNES.plusDays(4), null, 9L, Instant.EPOCH);
        Person ana = persona(1L, true, LUNES.minusDays(30), null, List.of(vacaciones));
        List<PunchTime> marcas = List.of(entrada(LUNES, 8, 0), salida(LUNES, 17, 0),
                entrada(LUNES.plusDays(2), 9, 0), salida(LUNES.plusDays(2), 12, 0),   // miércoles feriado: trabajó
                entrada(LUNES.plusDays(5), 9, 0), salida(LUNES.plusDays(5), 11, 0));  // sábado: trabajó
        List<LocalDate> semanaCompleta = LUNES.datesUntil(LUNES.plusDays(7)).toList();
        Summary s = RESUMEN.resumir(ana, semanaCompleta, d -> HORARIO, Set.of(LUNES.plusDays(2)), marcas,
                a(LUNES.plusDays(7), 10, 0));

        // Lunes asistió, martes ausente, miércoles feriado, jueves y viernes vacaciones
        assertEquals(Integer.valueOf(4), s.workingDays());
        assertEquals(Integer.valueOf(1), s.attendedDays());
        assertEquals(Integer.valueOf(1), s.absentDays());
        assertEquals(Integer.valueOf(2), s.justifiedDays());
        assertEquals(2, s.restDaysWorked());   // el feriado y el sábado
        assertEquals(0, s.lateCount());        // las 09:00 del feriado no son atraso
    }

    @Test
    void hoyEsPendienteHastaSuHoraDeSalidaYLosDiasFuturosNoCuentan() {
        Summary manana = RESUMEN.resumir(persona(1L, true), SEMANA, d -> HORARIO, Set.of(), List.of(), a(LUNES, 12, 0));
        assertEquals(Integer.valueOf(1), manana.workingDays());   // solo hoy: martes a viernes todavía no llegan
        assertEquals(Integer.valueOf(1), manana.pendingDays());
        assertEquals(Integer.valueOf(0), manana.absentDays());

        Summary tarde = RESUMEN.resumir(persona(1L, true), List.of(LUNES), d -> HORARIO, Set.of(), List.of(),
                a(LUNES, 17, 0));
        assertEquals(Integer.valueOf(1), tarde.absentDays());   // ya pasó su hora de salida

        Summary enCurso = RESUMEN.resumir(persona(1L, true), List.of(LUNES), d -> HORARIO, Set.of(),
                List.of(entrada(LUNES, 7, 58)), a(LUNES, 12, 0));
        assertEquals(0, enCurso.incompleteWorkdays());   // la de hoy sigue en curso
    }

    @Test
    void sinControlDeHorarioNoHayAtrasosNiAusencias() {
        Summary s = RESUMEN.resumir(persona(4L, false), SEMANA, d -> HORARIO, Set.of(),
                List.of(entrada(LUNES, 9, 30), salida(LUNES, 13, 0)), a(LUNES.plusDays(5), 10, 0));
        assertNull(s.workingDays());
        assertNull(s.absentDays());
        assertEquals(0, s.lateCount());
        assertEquals(210, s.workedMinutes());
    }

    @Test
    void sinHorarioDeLaEmpresaNoHayAusencias() {
        Summary s = RESUMEN.resumir(persona(1L, true), SEMANA, d -> null, Set.of(), List.of(),
                a(LUNES.plusDays(5), 10, 0));
        assertEquals(Integer.valueOf(0), s.workingDays());
        assertEquals(Integer.valueOf(0), s.absentDays());
    }

    @Test
    void laJornadaQueCruzaLaMedianocheEsDelDiaDeSuEntrada() {
        Summary s = RESUMEN.resumir(persona(1L, true), List.of(LUNES), d -> HORARIO, Set.of(),
                List.of(entrada(LUNES, 20, 0), salida(LUNES.plusDays(1), 2, 0)), a(LUNES.plusDays(2), 10, 0));
        assertEquals(360, s.workedMinutes());
        assertEquals(0, s.incompleteWorkdays());
    }
}
