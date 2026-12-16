package com.asistencia;

import com.asistencia.core.application.AttendanceRules;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.asistencia.DeskPunchTest.LAT;
import static com.asistencia.DeskPunchTest.LNG;
import static com.asistencia.DeskPunchTest.empleado;
import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static com.asistencia.DeskPunchTest.marcar;
import static com.asistencia.DeskPunchTest.qrDeLaPc;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

/** Con {@code asistencia.ubicacion.fuera-de-zona=RECHAZAR}, lejos o sin ubicación no se registra. */
@QuarkusTest
@TestProfile(DeskPunchRejectTest.Rechazar.class)
class DeskPunchRejectTest {

    @Inject
    TestClock reloj;

    @Inject
    AttendanceRules reglas;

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

    @Test
    void enTeletrabajoLejosDeLasSedesNoSeRechaza() {
        String admin = empresaEnEscritorio("mr-teletrabajo");
        DeskPunchTest.Empleado ana = empleado("mr-teletrabajo", admin, "A1");
        int id = given().cookie("admin_session", admin).get("/api/admin/employees").then()
                .extract().path("find { it.code == 'A1' }.id");
        String hoy = reglas.diaDe(reloj.instant()).toString();
        given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("employeeId", id, "from", hoy, "to", hoy)).post("/api/admin/remote-work")
                .then().statusCode(201);

        marcar(ana, qrDeLaPc(ana), LAT + 0.01, LNG).then().statusCode(200)
                .body("fueraDeZona", is(false)).body("teletrabajo", is(true));
    }
}
