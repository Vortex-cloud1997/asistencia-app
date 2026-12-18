package com.asistencia.core.domain.model;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuditEntryTest {

    private static AuditEntry con(Map<String, Change> cambios) {
        return AuditEntry.nueva(1L, Actor.operador(), CoreAuditAction.EMPLOYEE_PIN_RESET, 7L, 7L, cambios, null,
                Instant.EPOCH);
    }

    @Test
    void laAccionDiceSuCodigoYSobreQueActua() {
        AuditEntry e = con(Map.of());
        assertEquals("EMPLOYEE_PIN_RESET", e.accion());
        assertEquals("EMPLOYEE", e.entidad());
        assertEquals(7L, e.employeeId());
    }

    @Test
    void nuncaGuardaDatosSensibles() {
        for (String campo : new String[] {"pin", "temporaryPin", "activationLink", "apiKey", "token", "password"}) {
            assertThrows(IllegalArgumentException.class, () -> con(Map.of(campo, Change.nuevo("x"))), campo);
        }
    }
}
