package com.asistencia.core.domain.model;

import com.asistencia.shared.domain.error.DomainException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Distancia a la oficina (Haversine) y «fuera de zona». Sin servidor ni base. */
class OfficeLocationTest {

    private final OfficeLocation oficina = new OfficeLocation(-2.17, -79.92, 150);

    @Test
    void unaMilesimaDeGradoDeLatitudSonUnos111Metros() {
        assertEquals(111, oficina.distanciaA(-2.169, -79.92), 1);
        assertEquals(0, oficina.distanciaA(-2.17, -79.92));
    }

    @Test
    void elBordeDelRadioCuentaComoDentro() {
        // 0,00134° de latitud ≈ 149 m; 0,00136° ≈ 151 m
        assertFalse(oficina.ubicar(-2.17 + 0.00134, -79.92, 10).fueraDeZona());
        assertTrue(oficina.ubicar(-2.17 + 0.00136, -79.92, 10).fueraDeZona());
    }

    @Test
    void sinCoordenadasEsFueraDeZonaSinDistancia() {
        PunchLocation sin = oficina.ubicar(null, null, null);
        assertTrue(sin.fueraDeZona());
        assertNull(sin.distanciaM());
    }

    @Test
    void laPrecisionSoloSeGuarda() {
        PunchLocation imprecisa = oficina.ubicar(-2.17, -79.92, 2_000);
        assertFalse(imprecisa.fueraDeZona());
        assertEquals(2_000, imprecisa.precisionM());
    }

    @Test
    void coordenadasFueraDeRangoONegativasSeRechazan() {
        assertThrows(DomainException.class, () -> oficina.ubicar(91.0, 0.0, 5));
        assertThrows(DomainException.class, () -> oficina.ubicar(0.0, 181.0, 5));
        assertThrows(DomainException.class, () -> oficina.ubicar(0.0, 0.0, -1));
    }
}
