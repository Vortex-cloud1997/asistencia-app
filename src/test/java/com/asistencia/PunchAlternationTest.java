package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * ENTRADA/SALIDA de punta a punta: celular pide QR, tablet lo valida. El reloj de prueba
 * avanza las horas; cada prueba usa su propio empleado (0911..0914, db/test).
 */
@QuarkusTest
class PunchAlternationTest {

    private static final String LLAVE_DEMO = "demo-llave-tablet-cambiar-en-produccion";
    private static final String IP = "192.0.2.50";

    @Inject
    TestClock reloj;

    @Test
    void turnoNocturnoCruzaLaMedianoche() {
        String sesion = sesion("0911");
        assertEquals(List.of("ENTRADA", "SALIDA", "ENTRADA"), List.of(
                marcar(sesion),                          // 22:00
                marcarTras(sesion, Duration.ofHours(8)), // 06:00 del día siguiente
                marcarTras(sesion, Duration.ofHours(16))));
    }

    @Test
    void conAlmuerzoSeAlternanCuatroMarcas() {
        String sesion = sesion("0912");
        assertEquals(List.of("ENTRADA", "SALIDA", "ENTRADA", "SALIDA"), List.of(
                marcar(sesion),
                marcarTras(sesion, Duration.ofHours(4)),
                marcarTras(sesion, Duration.ofHours(1)),
                marcarTras(sesion, Duration.ofHours(4))));
    }

    @Test
    void unaSalidaOlvidadaNoInvierteElDiaSiguiente() {
        String sesion = sesion("0913");
        assertEquals(List.of("ENTRADA", "ENTRADA", "SALIDA"), List.of(
                marcar(sesion),
                marcarTras(sesion, Duration.ofHours(24)),
                marcarTras(sesion, Duration.ofHours(9))));
    }

    // ---------- Ayudas ----------

    private String marcarTras(String sesion, Duration espera) {
        reloj.adelantar(espera);
        return marcar(sesion);
    }

    /** Un ciclo completo: latido de la tablet, QR del celular y validación. Devuelve el tipo registrado. */
    private static String marcar(String sesion) {
        given().header("X-Llave-Equipo", LLAVE_DEMO).header("X-Forwarded-For", IP)
                .post("/api/latido").then().statusCode(204);
        String token = given().cookie("sesion", sesion).header("X-Forwarded-For", IP)
                .post("/api/qr/token").then().statusCode(200).extract().path("token");
        return given().header("X-Llave-Equipo", LLAVE_DEMO).header("X-Forwarded-For", IP)
                .contentType(ContentType.JSON).body(Map.of("token", token))
                .post("/api/validar").then().statusCode(200).extract().path("tipo");
    }

    private static String sesion(String codigo) {
        Response respuesta = given().contentType(ContentType.JSON).header("X-Forwarded-For", IP)
                .body(Map.of("empresa", "demo", "codigo", codigo, "pin", "1234"))
                .post("/api/login");
        respuesta.then().statusCode(200);
        PrivacyTestSupport.aceptarAviso(respuesta.getCookie("sesion"));
        return respuesta.getCookie("sesion");
    }
}
