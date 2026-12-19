package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.PunchCorrection.Reason;
import com.asistencia.shared.domain.error.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PunchCorrectionTest {

    private static final ZoneId ZONA = ZoneId.of("America/Guayaquil");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 18);
    private static final Instant AHORA = HOY.atTime(12, 0).atZone(ZONA).toInstant();

    private static Instant a(LocalDate dia, int hora) {
        return dia.atTime(hora, 0).atZone(ZONA).toInstant();
    }

    private static PunchCorrection agregar(Instant momento, Reason motivo, String nota, boolean trabajaba) {
        return PunchCorrection.agregarDesdePanel(1L, 7L, PunchType.SALIDA, momento, motivo, nota, 3L, false, trabajaba,
                AHORA, ZONA);
    }

    private static void falla(CoreError error, Executable accion) {
        assertEquals(error, assertThrows(DomainException.class, accion).code());
    }

    @Test
    void agregarUnaMarcaDelMesEnCursoQuedaAprobada() {
        PunchCorrection c = agregar(a(HOY.withDayOfMonth(1), 17), Reason.OLVIDO, "  Avisó por teléfono ", true);
        assertEquals(PunchCorrection.Status.APROBADO, c.estado());
        assertEquals("Avisó por teléfono", c.nota());
    }

    @Test
    void niDelMesPasadoNiAFuturoNiFueraDelEmpleo() {
        falla(CoreError.CORRECCION_FUERA_DEL_MES, () -> agregar(a(HOY.withDayOfMonth(1).minusDays(1), 17),
                Reason.OLVIDO, null, true));
        falla(CoreError.CORRECCION_NO_VALIDA, () -> agregar(a(HOY, 13), Reason.OLVIDO, null, true));   // a futuro
        falla(CoreError.CORRECCION_FUERA_DEL_EMPLEO, () -> agregar(a(HOY, 8), Reason.OLVIDO, null, false));
    }

    @Test
    void elMotivoEsObligatorioYLaNotaCorta() {
        falla(CoreError.CORRECCION_NO_VALIDA, () -> agregar(a(HOY, 8), null, null, true));
        falla(CoreError.CORRECCION_NO_VALIDA, () -> agregar(a(HOY, 8), Reason.OTRO, "x".repeat(201), true));
    }

    @Test
    void anularSoloMarcasDelMesEnCurso() {
        PunchCorrection c = PunchCorrection.anularDesdePanel(1L, 7L, 50L, a(HOY, 8), Reason.MARCO_POR_ERROR, null, 3L,
                true, AHORA, ZONA);
        assertEquals(50L, c.marcacionId());
        assertEquals(true, c.autocorreccion());
        falla(CoreError.CORRECCION_FUERA_DEL_MES, () -> PunchCorrection.anularDesdePanel(1L, 7L, 50L,
                a(HOY.minusMonths(1), 8), Reason.MARCO_POR_ERROR, null, 3L, false, AHORA, ZONA));
    }
}
