package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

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

    // ---------- Corregir las fechas de un período ----------

    private static final LocalDate INICIO = HOY.minusDays(30);

    private static EmploymentPeriod corregir(EmploymentHistory historia, long id, LocalDate desde, LocalDate hasta,
                                             Set<LocalDate> jornadas, List<LeaveRequest> permisos) {
        return historia.correccion(id, desde, hasta, HOY, jornadas, permisos);
    }

    private static LeaveRequest permiso(LocalDate desde, LocalDate hasta) {
        return LeaveRequest.aprobadoDesdePanel(1L, 7L, LeaveRequest.LeaveType.VACACIONES, desde, hasta, null, 3L,
                Instant.EPOCH);
    }

    @Test
    void seCorrigeElInicioDelAbiertoYElFinDeUnoCerrado() {
        EmploymentHistory historia = new EmploymentHistory(List.of(
                periodo(1, HOY.minusDays(90), HOY.minusDays(60)), periodo(2, INICIO, null)));
        EmploymentPeriod abierto = corregir(historia, 2, INICIO.minusDays(5), null, Set.of(), List.of());
        assertEquals(INICIO.minusDays(5), abierto.desde());
        assertNull(abierto.hasta());
        assertEquals(2L, abierto.id());   // el mismo período, corregido
        assertEquals(HOY.minusDays(58),
                corregir(historia, 1, HOY.minusDays(90), HOY.minusDays(58), Set.of(), List.of()).hasta());
    }

    @Test
    void elAbiertoSigueAbiertoYElFinNoEsFuturoNiAnteriorAlInicio() {
        EmploymentHistory historia = new EmploymentHistory(List.of(
                periodo(1, HOY.minusDays(90), HOY.minusDays(60)), periodo(2, INICIO, null)));
        // Para cerrar el abierto está la baja
        falla(CoreError.FECHA_DE_BAJA_NO_VALIDA, () -> corregir(historia, 2, INICIO, HOY, Set.of(), List.of()));
        falla(CoreError.FECHA_DE_BAJA_NO_VALIDA,
                () -> corregir(historia, 1, HOY.minusDays(90), null, Set.of(), List.of()));
        falla(CoreError.FECHA_DE_BAJA_NO_VALIDA,
                () -> corregir(historia, 1, HOY.minusDays(70), HOY.minusDays(80), Set.of(), List.of()));
        falla(CoreError.FECHA_DE_INGRESO_NO_VALIDA,
                () -> corregir(historia, 2, HOY.minusDays(400), null, Set.of(), List.of()));
        falla(CoreError.PERIODO_LABORAL_NO_ENCONTRADO, () -> corregir(historia, 99, INICIO, null, Set.of(), List.of()));
    }

    @Test
    void noSeCruzaNiQuedaPegadoAOtroPeriodo() {
        EmploymentHistory historia = new EmploymentHistory(List.of(
                periodo(1, HOY.minusDays(90), HOY.minusDays(60)), periodo(2, INICIO, null)));
        // El cerrado no puede terminar dentro del abierto…
        falla(CoreError.PERIODO_LABORAL_SE_CRUZA,
                () -> corregir(historia, 1, HOY.minusDays(90), INICIO.plusDays(2), Set.of(), List.of()));
        // …ni el día antes de que empiece: pegados serían uno solo
        falla(CoreError.PERIODO_LABORAL_SE_CRUZA,
                () -> corregir(historia, 1, HOY.minusDays(90), INICIO.minusDays(1), Set.of(), List.of()));
        // Con un día fuera, sí
        assertEquals(INICIO.minusDays(2),
                corregir(historia, 1, HOY.minusDays(90), INICIO.minusDays(2), Set.of(), List.of()).hasta());
        falla(CoreError.PERIODO_LABORAL_SE_CRUZA,
                () -> corregir(historia, 2, HOY.minusDays(60), null, Set.of(), List.of()));
    }

    @Test
    void noDejaFueraJornadasQueEstabanDentro() {
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, INICIO, null)));
        // Marcó el quinto día: el inicio no puede correrse a después de ese día
        falla(CoreError.PERIODO_LABORAL_DEJA_MARCAS,
                () -> corregir(historia, 1, INICIO.plusDays(10), null, Set.of(INICIO.plusDays(4)), List.of()));
        assertEquals(INICIO.plusDays(4),
                corregir(historia, 1, INICIO.plusDays(4), null, Set.of(INICIO.plusDays(4)), List.of()).desde());
    }

    @Test
    void elTurnoNocturnoDelUltimoDiaNoImpideCerrarEseDia() {
        // Su última jornada empezó el día 20 y su SALIDA fue el 21 de madrugada: la jornada es del 20
        LocalDate ultimoDia = HOY.minusDays(10);
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, INICIO, ultimoDia.plusDays(3))));
        assertEquals(ultimoDia,
                corregir(historia, 1, INICIO, ultimoDia, Set.of(ultimoDia), List.of()).hasta());
        // Una jornada que EMPIEZA después sí queda fuera
        falla(CoreError.PERIODO_LABORAL_DEJA_MARCAS,
                () -> corregir(historia, 1, INICIO, ultimoDia, Set.of(ultimoDia.plusDays(1)), List.of()));
    }

    @Test
    void noDejaFueraPermisosAprobadosQueEstabanDentro() {
        EmploymentHistory historia = new EmploymentHistory(List.of(periodo(1, INICIO, null)));
        LeaveRequest vacaciones = permiso(INICIO.plusDays(2), INICIO.plusDays(6));
        falla(CoreError.PERIODO_LABORAL_DEJA_PERMISOS,
                () -> corregir(historia, 1, INICIO.plusDays(4), null, Set.of(), List.of(vacaciones)));
        // Uno anulado ya no cuenta
        LeaveRequest anulado = vacaciones.anulado(3L, Instant.EPOCH);
        assertEquals(INICIO.plusDays(4),
                corregir(historia, 1, INICIO.plusDays(4), null, Set.of(), List.of(anulado)).desde());
    }
}
