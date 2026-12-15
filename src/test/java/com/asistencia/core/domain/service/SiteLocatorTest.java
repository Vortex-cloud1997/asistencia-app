package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.service.SiteLocator.Placement;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Su sede, otra sede o fuera de zona. Sin servidor ni base. Sur y este a ~2,2 km, radio 150 m. */
class SiteLocatorTest {

    private static final OfficeSite SUR = new OfficeSite(1L, 9L, "Oficina sur", new OfficeLocation(-2.19, -79.90, 150), true, true);
    private static final OfficeSite ESTE = new OfficeSite(2L, 9L, "Oficina este", new OfficeLocation(-2.17, -79.90, 150), false, true);
    private static final OfficeSite BODEGA = new OfficeSite(3L, 9L, "Bodega", null, false, true);   // solo tablets
    private static final List<OfficeSite> SEDES = List.of(SUR, ESTE, BODEGA);

    @Test
    void enSuSede() {
        Placement p = SiteLocator.ubicar(SEDES, 1L, -2.19, -79.90, 10);
        assertEquals(1L, p.siteId());
        assertFalse(p.otraSede());
        assertFalse(p.ubicacion().fueraDeZona());
    }

    @Test
    void enOtraSedeSeRegistraComoOtraSede() {
        Placement p = SiteLocator.ubicar(SEDES, 1L, -2.17, -79.90, 10);
        assertEquals(2L, p.siteId());
        assertEquals("Oficina este", p.sede());
        assertTrue(p.otraSede());
        assertFalse(p.ubicacion().fueraDeZona());
        assertEquals(0, p.ubicacion().distanciaM());   // la distancia es a la sede donde quedó
    }

    @Test
    void lejosDeTodasEsFueraDeZonaConLaDistanciaASuSede() {
        Placement p = SiteLocator.ubicar(SEDES, 1L, -2.20, -79.90, 10);   // ~1,1 km al sur de la sur
        assertNull(p.siteId());
        assertFalse(p.otraSede());
        assertTrue(p.ubicacion().fueraDeZona());
        assertEquals(1112, p.ubicacion().distanciaM(), 2);
    }

    @Test
    void siSuSedeNoTieneUbicacionLaDistanciaEsALaMasCercana() {
        Placement p = SiteLocator.ubicar(SEDES, 3L, -2.20, -79.90, 10);
        assertTrue(p.ubicacion().fueraDeZona());
        assertEquals(1112, p.ubicacion().distanciaM(), 2);   // a la sur
    }

    @Test
    void lasSedesDesactivadasNoCuentan() {
        OfficeSite esteInactiva = new OfficeSite(2L, 9L, "Oficina este", ESTE.ubicacion(), false, false);
        Placement p = SiteLocator.ubicar(List.of(SUR, esteInactiva), 1L, -2.17, -79.90, 10);
        assertNull(p.siteId());
        assertTrue(p.ubicacion().fueraDeZona());
    }

    @Test
    void sinCoordenadasEsFueraDeZona() {
        Placement p = SiteLocator.ubicar(SEDES, 1L, null, null, null);
        assertNull(p.siteId());
        assertTrue(p.ubicacion().fueraDeZona());
        assertNull(p.ubicacion().distanciaM());
    }
}
