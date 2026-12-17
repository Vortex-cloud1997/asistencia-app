package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    private static PunchTime entrada(LocalDate dia, int hora, int minuto) {
        return new PunchTime(PunchType.ENTRADA, a(dia, hora, minuto));
    }

    private static PunchTime salida(LocalDate dia, int hora, int minuto) {
        return new PunchTime(PunchType.SALIDA, a(dia, hora, minuto));
    }

    @Test
    void cuentaDiasAtrasosHorasYJornadasSinSalida() {
        Person ana = new Person(1L, true, LUNES.minusDays(30));
        List<PunchTime> marcas = List.of(
                entrada(LUNES, 7, 55), salida(LUNES, 17, 0),                   // a tiempo, 9 h 5 min
                entrada(LUNES.plusDays(1), 8, 20), salida(LUNES.plusDays(1), 17, 0),   // 15 min tarde (gracia 5)
                entrada(LUNES.plusDays(3), 8, 6));                              // 1 min tarde y sin salida
        // El miércoles no marcó; consulta el sábado
        Summary s = RESUMEN.resumir(ana, SEMANA, d -> HORARIO, marcas, a(LUNES.plusDays(5), 10, 0));

        assertEquals(Integer.valueOf(5), s.workingDays());
        assertEquals(3, s.daysWithEntry());
        assertEquals(Integer.valueOf(2), s.daysWithoutPunch());   // miércoles y viernes
        assertEquals(2, s.lateCount());
        assertEquals(16, s.lateMinutes());
        assertEquals(1, s.incompleteWorkdays());
        assertEquals(9 * 60 + 5 + 8 * 60 + 40, s.workedMinutes());
    }

    @Test
    void noDebeDiasAntesDeSuPrimeraMarcacionNiSiNuncaMarco() {
        Person nueva = new Person(2L, true, LUNES.plusDays(2));   // empezó el miércoles
        Summary s = RESUMEN.resumir(nueva, SEMANA, d -> HORARIO, List.of(entrada(LUNES.plusDays(2), 8, 0)),
                a(LUNES.plusDays(5), 10, 0));
        assertEquals(Integer.valueOf(3), s.workingDays());
        assertEquals(Integer.valueOf(2), s.daysWithoutPunch());

        Person sinMarcas = new Person(3L, true, null);
        Summary vacio = RESUMEN.resumir(sinMarcas, SEMANA, d -> HORARIO, List.of(), a(LUNES.plusDays(5), 10, 0));
        assertEquals(Integer.valueOf(0), vacio.workingDays());
        assertEquals(Integer.valueOf(0), vacio.daysWithoutPunch());
    }

    @Test
    void hoyCuentaComoSinMarcarSoloPasadaLaEntradaMasLaGracia() {
        Person ana = new Person(1L, true, LUNES.minusDays(30));
        assertFalse(RESUMEN.debioMarcar(ana, LUNES, HORARIO, a(LUNES, 8, 4)));
        assertTrue(RESUMEN.debioMarcar(ana, LUNES, HORARIO, a(LUNES, 8, 5)));
        assertFalse(RESUMEN.debioMarcar(ana, LUNES.plusDays(5), HORARIO, a(LUNES.plusDays(5), 12, 0)));   // sábado
        assertFalse(RESUMEN.debioMarcar(ana, LUNES, null, a(LUNES, 12, 0)));   // sin horario

        Summary s = RESUMEN.resumir(ana, List.of(LUNES), d -> HORARIO, List.of(entrada(LUNES, 7, 58)),
                a(LUNES, 12, 0));
        assertEquals(0, s.incompleteWorkdays());   // la de hoy sigue en curso
    }

    @Test
    void sinControlDeHorarioNoHayAtrasosNiDiasSinMarcar() {
        Person confianza = new Person(4L, false, LUNES.minusDays(30));
        Summary s = RESUMEN.resumir(confianza, SEMANA, d -> HORARIO,
                List.of(entrada(LUNES, 9, 30), salida(LUNES, 13, 0)), a(LUNES.plusDays(5), 10, 0));
        assertNull(s.workingDays());
        assertNull(s.daysWithoutPunch());
        assertEquals(0, s.lateCount());
        assertEquals(1, s.daysWithEntry());
        assertEquals(210, s.workedMinutes());
    }

    @Test
    void laJornadaQueCruzaLaMedianocheEsDelDiaDeSuEntrada() {
        Person ana = new Person(1L, true, LUNES.minusDays(30));
        Summary s = RESUMEN.resumir(ana, List.of(LUNES), d -> HORARIO,
                List.of(entrada(LUNES, 20, 0), salida(LUNES.plusDays(1), 2, 0)), a(LUNES.plusDays(2), 10, 0));
        assertEquals(360, s.workedMinutes());
        assertEquals(0, s.incompleteWorkdays());
    }
}
