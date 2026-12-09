package com.asistencia.dominio.servicio;

import com.asistencia.dominio.modelo.Jornada;
import com.asistencia.dominio.modelo.Marca;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

import static com.asistencia.dominio.modelo.TipoMarcacion.ENTRADA;
import static com.asistencia.dominio.modelo.TipoMarcacion.SALIDA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Armado de jornadas, sin base de datos ni servidor. Horas locales de Guayaquil. */
class ArmadorDeJornadasTest {

    private static final ZoneId GUAYAQUIL = ZoneId.of("America/Guayaquil");
    private static final LocalDate MARTES = LocalDate.of(2026, 12, 8);
    private static final LocalDate MIERCOLES = MARTES.plusDays(1);

    private final ArmadorDeJornadas armador = new ArmadorDeJornadas(Duration.ofHours(4), GUAYAQUIL);

    @Test
    void jornadaNormal() {
        Jornada jornada = unica(armar(entrada(MARTES, "08:00"), salida(MARTES, "17:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(Duration.ofHours(9), jornada.trabajado());
        assertTrue(jornada.estaCompleta());
    }

    @Test
    void elAlmuerzoNoParteLaJornada() {
        Jornada jornada = unica(armar(entrada(MARTES, "08:00"), salida(MARTES, "12:00"),
                entrada(MARTES, "13:00"), salida(MARTES, "17:00")));

        assertEquals(2, jornada.tramos().size());
        assertEquals(Duration.ofHours(8), jornada.trabajado());
        assertEquals(en(MARTES, "08:00"), jornada.primeraEntrada());
        assertEquals(en(MARTES, "17:00"), jornada.ultimaSalida().orElseThrow());
    }

    @Test
    void elTurnoNocturnoPerteneceAlDiaDeSuEntrada() {
        Jornada jornada = unica(armar(entrada(MARTES, "22:00"), salida(MIERCOLES, "06:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(Duration.ofHours(8), jornada.trabajado());
    }

    @Test
    void elAlmuerzoDeMadrugadaSigueEnLaMismaJornada() {
        Jornada jornada = unica(armar(entrada(MARTES, "22:00"), salida(MIERCOLES, "02:00"),
                entrada(MIERCOLES, "03:00"), salida(MIERCOLES, "06:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(Duration.ofHours(7), jornada.trabajado());
    }

    @Test
    void unaSalidaOlvidadaDejaLaJornadaIncompletaSinInventarHoras() {
        List<Jornada> jornadas = armar(entrada(MARTES, "08:00"),
                entrada(MIERCOLES, "08:00"), salida(MIERCOLES, "17:00"));

        assertEquals(2, jornadas.size());
        assertFalse(jornadas.get(0).estaCompleta());
        assertEquals(Duration.ZERO, jornadas.get(0).trabajado());
        assertTrue(jornadas.get(1).ultimaSalida().isPresent());
        assertEquals(Duration.ofHours(9), jornadas.get(1).trabajado());
    }

    @Test
    void unaPausaLargaEmpiezaOtraJornada() {
        List<Jornada> jornadas = armar(entrada(MARTES, "08:00"), salida(MARTES, "12:00"),
                entrada(MARTES, "17:00"), salida(MARTES, "21:00"));

        assertEquals(2, jornadas.size());
        assertEquals(MARTES, jornadas.get(1).fecha());
    }

    @Test
    void unaJornadaEnCursoQuedaIncompleta() {
        Jornada jornada = unica(armar(entrada(MARTES, "08:00")));

        assertFalse(jornada.estaCompleta());
        assertTrue(jornada.ultimaSalida().isEmpty());
    }

    @Test
    void unaSalidaSinSuEntradaEnElRangoSeIgnora() {
        Jornada jornada = unica(armar(salida(MARTES, "06:00"), entrada(MARTES, "22:00"), salida(MIERCOLES, "06:00")));

        assertEquals(MARTES, jornada.fecha());
        assertEquals(en(MARTES, "22:00"), jornada.primeraEntrada());
    }

    @Test
    void elOrdenDeLlegadaNoImporta() {
        Jornada jornada = unica(armar(salida(MARTES, "17:00"), entrada(MARTES, "08:00")));

        assertEquals(Duration.ofHours(9), jornada.trabajado());
    }

    // ---------- Ayudas ----------

    private List<Jornada> armar(Marca... marcas) {
        return armador.armar(Arrays.asList(marcas));
    }

    private static Jornada unica(List<Jornada> jornadas) {
        assertEquals(1, jornadas.size());
        return jornadas.getFirst();
    }

    private static Marca entrada(LocalDate dia, String hora) {
        return new Marca(ENTRADA, en(dia, hora));
    }

    private static Marca salida(LocalDate dia, String hora) {
        return new Marca(SALIDA, en(dia, hora));
    }

    private static Instant en(LocalDate dia, String hora) {
        return LocalDateTime.of(dia, LocalTime.parse(hora)).atZone(GUAYAQUIL).toInstant();
    }
}
