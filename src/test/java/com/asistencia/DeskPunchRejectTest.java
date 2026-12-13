package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.asistencia.DeskPunchTest.LAT;
import static com.asistencia.DeskPunchTest.LNG;
import static com.asistencia.DeskPunchTest.empleado;
import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static com.asistencia.DeskPunchTest.marcar;
import static com.asistencia.DeskPunchTest.qrDeLaPc;
import static org.hamcrest.Matchers.is;

/** Con {@code asistencia.ubicacion.fuera-de-zona=RECHAZAR}, lejos o sin ubicación no se registra. */
@QuarkusTest
@TestProfile(DeskPunchRejectTest.Rechazar.class)
class DeskPunchRejectTest {

    public static class Rechazar implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("asistencia.ubicacion.fuera-de-zona", "RECHAZAR");
        }
    }

    @Test
    void fueraDeZonaSeRechazaYElTokenNoSeGasta() {
        String admin = empresaEnEscritorio("mr-lejos");
        DeskPunchTest.Empleado ana = empleado("mr-lejos", admin, "A1");
        String token = qrDeLaPc(ana);

        marcar(ana, token, LAT + 0.01, LNG).then().statusCode(403).body("motivo", is("FUERA_DE_ZONA"));
        marcar(ana, token, null, null).then().statusCode(403).body("motivo", is("FUERA_DE_ZONA"));
        marcar(ana, token, LAT, LNG).then().statusCode(200).body("fueraDeZona", is(false));
    }
}
