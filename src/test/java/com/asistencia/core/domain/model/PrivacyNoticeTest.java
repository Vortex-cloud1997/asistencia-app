package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrivacyNoticeTest {

    private static final Instant AHORA = Instant.parse("2027-01-05T13:00:00Z");

    private static PrivacyNotice publicado(int version, String contacto, int dias) {
        return new PrivacyNotice(10L + version, 1L, version, "Aviso de {empresa}. Escribe a {contacto}. {dias} días.",
                contacto, dias, 5L, AHORA);
    }

    @Test
    void publicarDaLaVersionSiguienteYLimpiaElTexto() {
        PrivacyNotice primera = PrivacyNotice.publicar(1L, 0, "  Hola  ", "   ", 90, 5L, AHORA);
        assertEquals(1, primera.version());
        assertEquals("Hola", primera.texto());
        assertNull(primera.contacto());   // vacío = «Recursos Humanos de la empresa»
        assertEquals(4, PrivacyNotice.publicar(1L, 3, "Hola", null, 90, 5L, AHORA).version());
    }

    @Test
    void rechazaLoQueNoSePodriaPublicar() {
        for (Runnable malo : new Runnable[] {
                () -> PrivacyNotice.publicar(1L, 0, null, null, 90, 5L, AHORA),
                () -> PrivacyNotice.publicar(1L, 0, "  ", null, 90, 5L, AHORA),
                () -> PrivacyNotice.publicar(1L, 0, "x".repeat(8001), null, 90, 5L, AHORA),
                () -> PrivacyNotice.publicar(1L, 0, "Hola", "x".repeat(201), 90, 5L, AHORA),
                () -> PrivacyNotice.publicar(1L, 0, "Hola", null, 29, 5L, AHORA),
                () -> PrivacyNotice.publicar(1L, 0, "Hola", null, 366, 5L, AHORA)}) {
            DomainException e = assertThrows(DomainException.class, malo::run);
            assertEquals(CoreError.AVISO_NO_VALIDO, e.code());
        }
        PrivacyNotice.publicar(1L, 0, "x".repeat(8000), "x".repeat(200), 30, 5L, AHORA);    // los bordes valen
        PrivacyNotice.publicar(1L, 0, "Hola", null, 365, 5L, AHORA);
    }

    @Test
    void rellenaLosMarcadoresConLosDatosDeLaEmpresa() {
        ActivePrivacyNotice aviso = ActivePrivacyNotice.de(publicado(2, "rrhh@demo.ec", 60));
        assertEquals("Aviso de Demo S.A.. Escribe a rrhh@demo.ec. 60 días.", aviso.rellenar("Demo S.A."));
        ActivePrivacyNotice sinContacto = ActivePrivacyNotice.de(publicado(2, null, 60));
        assertEquals("Aviso de Demo. Escribe a Recursos Humanos de Demo. 60 días.", sinContacto.rellenar("Demo"));
    }

    @Test
    void laPlantillaBaseNoDejaMarcadoresSinRellenar() {
        String texto = ActivePrivacyNotice.base(90).rellenar("Demo");
        assertFalse(texto.contains("{"), texto);
        assertTrue(texto.contains("Demo"));
        assertTrue(texto.contains("90 días"));
        assertTrue(texto.contains("Recursos Humanos de Demo"));
    }

    @Test
    void laClaveDiceDeDondeVieneLaVersion() {
        assertEquals("base-" + PrivacyNoticeTemplate.VERSION, ActivePrivacyNotice.base(90).clave());
        assertEquals("empresa-3", ActivePrivacyNotice.de(publicado(3, null, 90)).clave());
    }

    @Test
    void unAcuseCubreSoloLaVersionQueLeyo() {
        ActivePrivacyNotice base = ActivePrivacyNotice.base(90);
        ActivePrivacyNotice v1 = ActivePrivacyNotice.de(publicado(1, null, 90));
        ActivePrivacyNotice v2 = ActivePrivacyNotice.de(publicado(2, null, 90));

        PrivacyAck leyoBase = PrivacyAck.de(1L, 7L, base, AHORA);
        PrivacyAck leyoV1 = PrivacyAck.de(1L, 7L, v1, AHORA);
        assertTrue(base.cubiertoPor(leyoBase));
        assertFalse(v1.cubiertoPor(leyoBase));   // la empresa publicó la suya: debe leerla
        assertTrue(v1.cubiertoPor(leyoV1));
        assertFalse(v2.cubiertoPor(leyoV1));     // otra versión: vuelve a leer
        assertFalse(base.cubiertoPor(null));     // nunca aceptó

        PrivacyAck otraBase = new PrivacyAck(null, 1L, 7L, null, PrivacyNoticeTemplate.VERSION + 1, AHORA);
        assertFalse(base.cubiertoPor(otraBase));   // otra versión de la plantilla base
    }

    @Test
    void unAcuseApuntaAUnaCosaOALaOtra() {
        assertThrows(IllegalArgumentException.class, () -> new PrivacyAck(null, 1L, 7L, 3L, 1, AHORA));
        assertThrows(IllegalArgumentException.class, () -> new PrivacyAck(null, 1L, 7L, null, null, AHORA));
    }
}
