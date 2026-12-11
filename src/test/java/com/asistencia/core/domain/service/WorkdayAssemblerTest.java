package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.PunchTime;
import com.asistencia.core.domain.model.Workday;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

import static com.asistencia.core.domain.model.PunchType.ENTRADA;
import static com.asistencia.core.domain.model.PunchType.SALIDA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Armado de jornadas, sin base de datos ni servidor. Horas locales de Guayaquil. */
class WorkdayAssemblerTest {

    private static final ZoneId GUAYAQUIL = ZoneId.of("America/Guayaquil");
    private static final LocalDate MARTES = LocalDate.of(2026, 12, 8);
    private static final LocalDate MIERCOLES = MARTES.plusDays(1);

    private final WorkdayAssembler armador = new WorkdayAssembler(Duration.ofHours(4), GUAYAQUIL);

    @Test
    void jornadaNormal() {
        Workday jornada = unica(armar(entrada(MARTES, "08:00"), salida(MARTES, "17:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(Duration.ofHours(9), jornada.trabajado());
        assertTrue(jornada.estaCompleta());
    }

    @Test
    void elAlmuerzoNoParteLaJornada() {
        Workday jornada = unica(armar(entrada(MARTES, "08:00"), salida(MARTES, "12:00"),
                entrada(MARTES, "13:00"), salida(MARTES, "17:00")));

        assertEquals(2, jornada.tramos().size());
        assertEquals(Duration.ofHours(8), jornada.trabajado());
        assertEquals(en(MARTES, "08:00"), jornada.primeraEntrada());
        assertEquals(en(MARTES, "17:00"), jornada.ultimaSalida().orElseThrow());
    }

    @Test
    void elTurnoNocturnoPerteneceAlDiaDeSuEntrada() {
        Workday jornada = unica(armar(entrada(MARTES, "22:00"), salida(MIERCOLES, "06:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(Duration.ofHours(8), jornada.trabajado());
    }

    @Test
    void elAlmuerzoDeMadrugadaSigueEnLaMismaJornada() {
        Workday jornada = unica(armar(entrada(MARTES, "22:00"), salida(MIERCOLES, "02:00"),
                entrada(MIERCOLES, "03:00"), salida(MIERCOLES, "06:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(Duration.ofHours(7), jornada.trabajado());
    }

    @Test
    void unaSalidaOlvidadaDejaLaJornadaIncompletaSinInventarHoras() {
        List<Workday> jornadas = armar(entrada(MARTES, "08:00"),
                entrada(MIERCOLES, "08:00"), salida(MIERCOLES, "17:00"));

        assertEquals(2, jornadas.size());
        assertFalse(jornadas.get(0).estaCompleta());
        assertEquals(Duration.ZERO, jornadas.get(0).trabajado());
        assertTrue(jornadas.get(1).ultimaSalida().isPresent());
        assertEquals(Duration.ofHours(9), jornadas.get(1).trabajado());
    }

    @Test
    void unaPausaLargaEmpiezaOtraJornada() {
        List<Workday> jornadas = armar(entrada(MARTES, "08:00"), salida(MARTES, "12:00"),
                entrada(MARTES, "17:00"), salida(MARTES, "21:00"));

        assertEquals(2, jornadas.size());
        assertEquals(MARTES, jornadas.get(1).fecha());
    }

    @Test
    void unaJornadaEnCursoQuedaIncompleta() {
        Workday jornada = unica(armar(entrada(MARTES, "08:00")));

        assertFalse(jornada.estaCompleta());
        assertTrue(jornada.ultimaSalida().isEmpty());
    }

    @Test
    void unaSalidaSinSuEntradaEnElRangoSeIgnora() {
        Workday jornada = unica(armar(salida(MARTES, "06:00"), entrada(MARTES, "22:00"), salida(MIERCOLES, "06:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(en(MARTES, "22:00"), jornada.primeraEntrada());
    }

    @Test
    void elOrdenDeLlegadaNoImporta() {
        Workday jornada = unica(armar(salida(MARTES, "17:00"), entrada(MARTES, "08:00")));

        assertEquals(Duration.ofHours(9), jornada.trabajado());
    }

    // ---------- Ayudas ----------

    private List<Workday> armar(PunchTime... marcas) {
        return armador.armar(Arrays.asList(marcas));
    }

    private static Workday unica(List<Workday> jornadas) {
        assertEquals(1, jornadas.size());
        return jornadas.getFirst();
    }

    private static PunchTime entrada(LocalDate dia, String hora) {
        return new PunchTime(ENTRADA, en(dia, hora));
    }

    private static PunchTime salida(LocalDate dia, String hora) {
        return new PunchTime(SALIDA, en(dia, hora));
    }

    private static Instant en(LocalDate dia, String hora) {
        return LocalDateTime.of(dia, LocalTime.parse(hora)).atZone(GUAYAQUIL).toInstant();
    }
}
