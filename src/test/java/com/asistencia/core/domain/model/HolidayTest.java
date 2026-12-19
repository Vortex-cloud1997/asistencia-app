package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Holiday.Origin;
import com.asistencia.shared.domain.error.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HolidayTest {

    private static final LocalDate NAVIDAD = LocalDate.of(2027, 12, 25);

    private static void falla(CoreError error, Executable accion) {
        assertEquals(error, assertThrows(DomainException.class, accion).code());
    }

    @Test
    void unFeriadoNecesitaFechaYNombreCorto() {
        assertEquals("Navidad", Holiday.manual(1L, NAVIDAD, "  Navidad ").nombre());
        falla(CoreError.FERIADO_NO_VALIDO, () -> Holiday.manual(1L, null, "Navidad"));
        falla(CoreError.FERIADO_NO_VALIDO, () -> Holiday.manual(1L, NAVIDAD, " "));
        falla(CoreError.FERIADO_NO_VALIDO, () -> Holiday.manual(1L, NAVIDAD, "x".repeat(81)));
        falla(CoreError.FERIADO_NO_VALIDO, () -> Holiday.manual(1L, LocalDate.of(1027, 12, 25), "Navidad"));
    }

    @Test
    void cambiarloLoVuelveManualYSinCambiosEsElMismo() {
        Holiday nacional = new Holiday(5L, 1L, NAVIDAD, "Navidad", Origin.PLANTILLA);
        assertSame(nacional, nacional.cambiado(NAVIDAD, " Navidad "));
        Holiday trasladado = nacional.cambiado(NAVIDAD.minusDays(1), "Navidad");
        assertEquals(Origin.MANUAL, trasladado.origen());
        assertEquals(5L, trasladado.id());
    }

    @Test
    void laPlantillaEsDeUnSoloAnioSinFechasRepetidasYQuedaOrdenada() {
        HolidayTemplate plantilla = new HolidayTemplate(2027, List.of(new HolidayTemplate.Entry(NAVIDAD, "Navidad"),
                new HolidayTemplate.Entry(LocalDate.of(2027, 1, 1), "Año Nuevo")));
        assertEquals(LocalDate.of(2027, 1, 1), plantilla.entradas().getFirst().fecha());
        falla(CoreError.PLANTILLA_DE_FERIADOS_NO_VALIDA, () -> new HolidayTemplate(2028,
                List.of(new HolidayTemplate.Entry(NAVIDAD, "Navidad"))));
        falla(CoreError.PLANTILLA_DE_FERIADOS_NO_VALIDA, () -> new HolidayTemplate(2027,
                List.of(new HolidayTemplate.Entry(NAVIDAD, "Navidad"), new HolidayTemplate.Entry(NAVIDAD, "Otra"))));
        falla(CoreError.PLANTILLA_DE_FERIADOS_NO_VALIDA, () -> new HolidayTemplate(2027, List.of()));
    }
}
