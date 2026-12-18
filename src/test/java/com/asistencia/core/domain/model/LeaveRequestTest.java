package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.LeaveRequest.LeaveStatus;
import com.asistencia.core.domain.model.LeaveRequest.LeaveType;
import com.asistencia.shared.domain.error.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeaveRequestTest {

    private static final LocalDate LUNES = LocalDate.of(2027, 1, 11);

    private static LeaveRequest vacaciones(LocalDate desde, LocalDate hasta) {
        return LeaveRequest.aprobadoDesdePanel(1L, 7L, LeaveType.VACACIONES, desde, hasta, null, 3L, Instant.EPOCH);
    }

    private static void falla(CoreError error, Executable accion) {
        assertEquals(error, assertThrows(DomainException.class, accion).code());
    }

    @Test
    void desdeElPanelQuedaAprobadoYJustificaSusDias() {
        LeaveRequest p = vacaciones(LUNES, LUNES.plusDays(4));
        assertEquals(LeaveStatus.APROBADO, p.estado());
        assertTrue(p.justifica(LUNES));
        assertTrue(p.justifica(LUNES.plusDays(4)));
        assertFalse(p.justifica(LUNES.plusDays(5)));
        assertNull(vacaciones(LUNES, LUNES).observacion());
    }

    @Test
    void fechasEnOrdenHastaUnAnioYObservacionCorta() {
        falla(CoreError.PERMISO_NO_VALIDO, () -> vacaciones(LUNES, LUNES.minusDays(1)));
        falla(CoreError.PERMISO_NO_VALIDO, () -> vacaciones(LUNES, LUNES.plusDays(366)));
        falla(CoreError.PERMISO_NO_VALIDO, () -> LeaveRequest.aprobadoDesdePanel(1L, 7L, null, LUNES, LUNES, null, 3L,
                Instant.EPOCH));
        falla(CoreError.PERMISO_NO_VALIDO, () -> LeaveRequest.aprobadoDesdePanel(1L, 7L, LeaveType.OTRO, LUNES, LUNES,
                "x".repeat(201), 3L, Instant.EPOCH));
    }

    @Test
    void anuladoYaNoJustificaNiSeCruzaYNoSeAnulaDosVeces() {
        LeaveRequest p = vacaciones(LUNES, LUNES.plusDays(4));
        LeaveRequest anulado = p.anulado(3L, Instant.EPOCH);
        assertEquals(LeaveStatus.ANULADO, anulado.estado());
        assertFalse(anulado.justifica(LUNES));
        assertFalse(anulado.seCruzaCon(vacaciones(LUNES, LUNES)));
        assertTrue(p.seCruzaCon(vacaciones(LUNES.plusDays(4), LUNES.plusDays(8))));
        falla(CoreError.PERMISO_YA_ANULADO, () -> anulado.anulado(3L, Instant.EPOCH));
    }
}
