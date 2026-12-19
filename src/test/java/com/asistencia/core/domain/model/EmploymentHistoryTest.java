package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmploymentHistoryTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 18);

    private static EmploymentPeriod periodo(long id, LocalDate desde, LocalDate hasta) {
        return new EmploymentPeriod(id, 1L, 7L, desde, hasta);
    }

    private static void falla(CoreError error, Executable accion) {
        assertEquals(error, assertThrows(DomainException.class, accion).code());
    }

    @Test
    void elIngresoPuedeSerDeHastaUnAnioAtrasOSesentaDiasAdelante() {
        assertEquals(HOY.minusDays(366), EmploymentHistory.ingreso(1L, 7L, HOY.minusDays(366), HOY).desde());
        assertEquals(HOY.plusDays(60), EmploymentHistory.ingreso(1L, 7L, HOY.plusDays(60), HOY).desde());
        falla(CoreError.FECHA_DE_INGRESO_NO_VALIDA, () -> EmploymentHistory.ingreso(1L, 7L, HOY.minusDays(367), HOY));
        falla(CoreError.FECHA_DE_INGRESO_NO_VALIDA, () -> EmploymentHistory.ingreso(1L, 7L, HOY.plusDays(61), HOY));
        falla(CoreError.FECHA_DE_INGRESO_NO_VALIDA, () -> EmploymentHistory.ingreso(1L, 7L, null, HOY));
    }

    @Test
    void laBajaCierraElPeriodoEseDiaYNoPuedeSerFuturaNiAnteriorAlIngreso() {
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, HOY.minusDays(30), null)));
        EmploymentPeriod cerrado = historia.baja(HOY.minusDays(2), HOY);
        assertEquals(HOY.minusDays(2), cerrado.hasta());
        assertEquals(1L, cerrado.id());   // el mismo período, no uno nuevo
        falla(CoreError.FECHA_DE_BAJA_NO_VALIDA, () -> historia.baja(HOY.plusDays(1), HOY));
        falla(CoreError.FECHA_DE_BAJA_NO_VALIDA, () -> historia.baja(HOY.minusDays(31), HOY));
    }

    @Test
    void noSeDaDeBajaAQuienYaEstaDeBaja() {
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, HOY.minusDays(30), HOY.minusDays(5))));
        falla(CoreError.EMPLEADO_YA_DE_BAJA, () -> historia.baja(HOY, HOY));
    }

    @Test
    void elReingresoConHuecoAbreUnPeriodoNuevoYElMesFueraNoCuenta() {
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, HOY.minusDays(90), HOY.minusDays(60))));
        EmploymentPeriod nuevo = historia.reingreso(1L, 7L, HOY.minusDays(20), HOY);
        assertNull(nuevo.id());
        assertEquals(HOY.minusDays(20), nuevo.desde());

        EmploymentHistory despues = new EmploymentHistory(List.of(historia.periodos().getFirst(),
                periodo(2, HOY.minusDays(20), null)));
        assertTrue(despues.trabajaba(HOY.minusDays(70)));
        assertFalse(despues.trabajaba(HOY.minusDays(40)));   // estuvo fuera: no es ausencia
        assertTrue(despues.trabajaba(HOY));
    }

    @Test
    void elReingresoSinHuecoReabreElMismoPeriodo() {
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, HOY.minusDays(30), HOY)));
        EmploymentPeriod reabierto = historia.reingreso(1L, 7L, HOY, HOY);   // baja por error, corregida el mismo día
        assertEquals(1L, reabierto.id());
        assertEquals(HOY.minusDays(30), reabierto.desde());
        assertTrue(reabierto.abierto());
        assertEquals(1L, historia.reingreso(1L, 7L, HOY.plusDays(1), HOY).id());   // al día siguiente: sin hueco
    }

    @Test
    void noSeReingresaAQuienEstaActivoNiAntesDeSuIngresoAnterior() {
        falla(CoreError.EMPLEADO_YA_ACTIVO, () -> new EmploymentHistory(List.of(periodo(1, HOY.minusDays(5), null)))
                .reingreso(1L, 7L, HOY, HOY));
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, HOY.minusDays(30), HOY.minusDays(10))));
        falla(CoreError.FECHA_DE_INGRESO_NO_VALIDA, () -> historia.reingreso(1L, 7L, HOY.minusDays(31), HOY));
    }

    @Test
    void losPeriodosSeOrdenanAunqueLleguenDesordenados() {
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(2, HOY.minusDays(10), null),
                periodo(1, HOY.minusDays(90), HOY.minusDays(60))));
        assertEquals(1L, historia.periodos().getFirst().id());
        assertEquals(2L, historia.ultimo().orElseThrow().id());
    }
}
