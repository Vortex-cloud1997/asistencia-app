package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.DayStatus;
import com.asistencia.core.domain.model.WorkSchedule;
import com.asistencia.core.domain.model.WorkSchedule.WorkHours;
import com.asistencia.core.domain.service.DayClassifier.DayFacts;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cada regla del clasificador, en su orden: la primera que aplica gana. */
class DayClassifierTest {

    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
    private static final DayClassifier CLASIFICADOR = new DayClassifier(ZONA);
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);
    private static final LocalDate SABADO = LUNES.plusDays(5);
    private static final WorkSchedule HORARIO = horario(LocalTime.of(8, 0), LocalTime.of(17, 0));
    /** Después de toda esa semana. */
    private static final Instant DESPUES = LUNES.plusDays(10).atStartOfDay(ZONA).toInstant();

    private static WorkSchedule horario(LocalTime entrada, LocalTime salida) {
        Map<DayOfWeek, WorkHours> dias = new EnumMap<>(DayOfWeek.class);
        for (int i = 0; i < 5; i++) {
            dias.put(DayOfWeek.MONDAY.plus(i), new WorkHours(entrada, salida));
        }
        return new WorkSchedule(1L, 1L, LUNES.minusMonths(1), 5, dias);
    }

    /** Por defecto: trabajaba, con control, horario normal, sin feriado ni permiso, sin marcas. */
    private static DayStatus un(LocalDate dia, boolean trabajaba, boolean control, WorkSchedule horario,
                                boolean feriado, boolean justificado, boolean marco, Instant ahora) {
        return CLASIFICADOR.clasificar(new DayFacts(dia, trabajaba, control, horario, feriado, justificado, marco), ahora);
    }

    private static Instant a(LocalDate dia, int hora, int minuto) {
        return dia.atTime(hora, minuto).atZone(ZONA).toInstant();
    }

    @Test
    void cadaReglaEnSuOrden() {
        assertEquals(DayStatus.NO_APLICA, un(LUNES, false, true, HORARIO, true, true, true, DESPUES));
        assertEquals(DayStatus.SIN_CONTROL, un(LUNES, true, false, HORARIO, false, false, false, DESPUES));
        assertEquals(DayStatus.FUTURO, un(LUNES, true, true, HORARIO, false, false, false, a(LUNES.minusDays(1), 9, 0)));
        assertEquals(DayStatus.SIN_HORARIO, un(LUNES, true, true, null, true, false, false, DESPUES));
        assertEquals(DayStatus.NO_LABORABLE, un(SABADO, true, true, HORARIO, true, true, true, DESPUES));
        assertEquals(DayStatus.FERIADO, un(LUNES, true, true, HORARIO, true, true, true, DESPUES));
        assertEquals(DayStatus.JUSTIFICADO, un(LUNES, true, true, HORARIO, false, true, true, DESPUES));
        assertEquals(DayStatus.ASISTIO, un(LUNES, true, true, HORARIO, false, false, true, DESPUES));
        assertEquals(DayStatus.AUSENTE, un(LUNES, true, true, HORARIO, false, false, false, DESPUES));
    }

    @Test
    void hoySinMarcarEsPendienteHastaSuHoraDeSalida() {
        assertEquals(DayStatus.PENDIENTE, un(LUNES, true, true, HORARIO, false, false, false, a(LUNES, 16, 59)));
        assertEquals(DayStatus.AUSENTE, un(LUNES, true, true, HORARIO, false, false, false, a(LUNES, 17, 0)));
    }

    @Test
    void conTurnoQueTerminaPasadaLaMedianocheSigueSiendoPendienteEsaNoche() {
        WorkSchedule nocturno = horario(LocalTime.of(20, 0), LocalTime.of(4, 0));
        assertEquals(DayStatus.PENDIENTE, un(LUNES, true, true, nocturno, false, false, false, a(LUNES, 23, 0)));
    }

    @Test
    void yaDebiaEntrarPasadaLaEntradaMasLaGracia() {
        assertFalse(CLASIFICADOR.yaDebiaEntrar(LUNES, HORARIO, a(LUNES, 8, 4)));
        assertTrue(CLASIFICADOR.yaDebiaEntrar(LUNES, HORARIO, a(LUNES, 8, 5)));
        assertFalse(CLASIFICADOR.yaDebiaEntrar(SABADO, HORARIO, a(SABADO, 12, 0)));
        assertFalse(CLASIFICADOR.yaDebiaEntrar(LUNES, null, a(LUNES, 12, 0)));
    }
}
