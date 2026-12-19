package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Fotos de las marcaciones en el panel: el reporte solo dice si existen y cada foto se pide aparte. */
@QuarkusTest
class PunchPhotoTest {

    private static final String LLAVE_DEMO = "demo-llave-tablet-cambiar-en-produccion";
    private static final String IP = "192.0.2.160";
    private static final byte[] FOTO = "foto-de-prueba".getBytes();

    @Test
    void laAdministradoraVeLaFotoDeSuEmpresaYNadieMasLaVe() {
        String panelDemo = AdminTestSupport.sesionNueva("demo", "fotos@demo.test");
        long marcacionId = marcarConFoto(panelDemo, "F201");

        List<Map<String, Object>> reporte = given().cookie("admin_session", panelDemo).get("/api/admin/daily-report")
                .then().statusCode(200).body("find { it.marcacionId == " + marcacionId + " }.foto", nullValue())
                .extract().path("findAll { it.marcacionId == " + marcacionId + " }");
        assertEquals(true, reporte.getFirst().get("conFoto"));
        assertEquals("TABLET", reporte.getFirst().get("origen"));   // las de la tablet no traen ubicación
        assertEquals(null, reporte.getFirst().get("ubicacion"));

        byte[] recibida = given().cookie("admin_session", panelDemo).get("/api/admin/punches/" + marcacionId + "/photo")
                .then().statusCode(200).contentType("image/jpeg").header("Cache-Control", "no-store")
                .extract().asByteArray();
        assertArrayEquals(FOTO, recibida);

        String panelBeta = AdminTestSupport.sesionNueva("beta", "fotos@beta.test");
        given().cookie("admin_session", panelBeta).get("/api/admin/punches/" + marcacionId + "/photo")
                .then().statusCode(404).body("motivo", is("FOTO_NO_ENCONTRADA"));
        given().get("/api/admin/punches/" + marcacionId + "/photo")
                .then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
    }

    // ---------- Ayudas ----------

    /** Empleado nuevo dado de alta en el panel, con PIN propio, que marca con foto en la tablet demo. */
    private static long marcarConFoto(String panel, String codigo) {
        String temporal = given().cookie("admin_session", panel).contentType(ContentType.JSON)
                .body(Map.of("code", codigo, "name", "Empleado Foto"))
                .post("/api/admin/employees").then().statusCode(201).extract().path("temporaryPin");
        Response ingreso = given().contentType(ContentType.JSON).header("X-Forwarded-For", IP)
                .body(Map.of("empresa", "demo", "codigo", codigo, "pin", temporal)).post("/api/login");
        String sesion = ingreso.getCookie("sesion");
        String propio = "2580".equals(temporal) ? "3691" : "2580";
        given().cookie("sesion", sesion).contentType(ContentType.JSON).body(Map.of("pin", propio))
                .post("/api/pin").then().statusCode(204);
        PrivacyTestSupport.aceptarAviso(sesion);

        given().header("X-Llave-Equipo", LLAVE_DEMO).header("X-Forwarded-For", IP).post("/api/latido")
                .then().statusCode(204);
        String token = given().cookie("sesion", sesion).header("X-Forwarded-For", IP).post("/api/qr/token")
                .then().statusCode(200).extract().path("token");
        given().header("X-Llave-Equipo", LLAVE_DEMO).header("X-Forwarded-For", IP).contentType(ContentType.JSON)
                .body(Map.of("token", token, "foto", Base64.getEncoder().encodeToString(FOTO)))
                .post("/api/validar").then().statusCode(200);

        List<Integer> ids = given().cookie("admin_session", panel).get("/api/admin/daily-report")
                .then().statusCode(200).extract().path("findAll { it.nombre == 'Empleado Foto' }.marcacionId");
        return ids.getLast();
    }
}
