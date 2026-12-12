package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.asistencia.AdminTestSupport.CONTRASENA;
import static com.asistencia.AdminTestSupport.LLAVE_OPERADOR;
import static com.asistencia.AdminTestSupport.activar;
import static com.asistencia.AdminTestSupport.login;
import static com.asistencia.AdminTestSupport.sesionNueva;
import static com.asistencia.AdminTestSupport.tokenDe;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

/** Modo escritorio por empresa: el operador lo activa con la ubicación de la oficina. Cada prueba usa su empresa. */
@QuarkusTest
class DeskModeTest {

    private static RequestSpecification operador() {
        return given().header("X-Operator-Key", LLAVE_OPERADOR).contentType(ContentType.JSON);
    }

    private static void crearEmpresa(String codigo) {
        operador().body(Map.of("code", codigo, "name", "Empresa " + codigo))
                .post("/api/operator/companies").then().statusCode(201);
    }

    private static Map<String, Object> ubicacion(Object latitud, Object longitud, Object radio) {
        return Map.of("latitude", latitud, "longitude", longitud, "radiusM", radio);
    }

    @Test
    void unaEmpresaNuevaEmpiezaEnModoTablet() {
        crearEmpresa("escritorio-a");
        given().get("/api/empresas/escritorio-a").then().statusCode(200).body("punchMode", is("TABLET"));
        operador().get("/api/operator/companies/escritorio-a/desk-settings").then().statusCode(404);
    }

    @Test
    void activarElModoEscritorioGuardaLaUbicacion() {
        crearEmpresa("escritorio-b");
        operador().body(ubicacion(-2.170998, -79.922359, 150))
                .put("/api/operator/companies/escritorio-b/desk-settings")
                .then().statusCode(200)
                // RestAssured lee los decimales de JSON como float
                .body("latitude", is(-2.170998f)).body("longitude", is(-79.922359f))
                .body("radiusM", is(150));

        // El branding público dice el modo, nunca la ubicación de la oficina
        given().get("/api/empresas/escritorio-b").then().statusCode(200)
                .body("punchMode", is("DESK")).body("$", not(hasKey("latitude")));
        operador().get("/api/operator/companies/escritorio-b/desk-settings")
                .then().statusCode(200).body("radiusM", is(150));

        // Cambiar la ubicación
        operador().body(ubicacion(-2.2, -79.9, 300)).put("/api/operator/companies/escritorio-b/desk-settings")
                .then().statusCode(200).body("radiusM", is(300));
    }

    @Test
    void volverAlModoTabletDescartaLaUbicacion() {
        crearEmpresa("escritorio-c");
        operador().body(ubicacion(10.5, -66.9, 100)).put("/api/operator/companies/escritorio-c/desk-settings")
                .then().statusCode(200);
        operador().delete("/api/operator/companies/escritorio-c/desk-settings").then().statusCode(204);

        given().get("/api/empresas/escritorio-c").then().body("punchMode", is("TABLET"));
        operador().get("/api/operator/companies/escritorio-c/desk-settings").then().statusCode(404);
    }

    @Test
    void datosFueraDeRangoOIncompletos() {
        crearEmpresa("escritorio-d");
        String ruta = "/api/operator/companies/escritorio-d/desk-settings";
        operador().body(ubicacion(91, 0, 100)).put(ruta).then().statusCode(400).body("motivo", is("DATOS_NO_VALIDOS"));
        operador().body(ubicacion(0, 181, 100)).put(ruta).then().statusCode(400);
        operador().body(ubicacion(0, 0, 0)).put(ruta).then().statusCode(400);
        operador().body(ubicacion(0, 0, 50_001)).put(ruta).then().statusCode(400);
        operador().body(Map.of("latitude", 0)).put(ruta).then().statusCode(400);
        given().get("/api/empresas/escritorio-d").then().body("punchMode", is("TABLET"));
    }

    @Test
    void empresaInexistenteYSinLlave() {
        operador().body(ubicacion(0, 0, 100)).put("/api/operator/companies/no-existe/desk-settings")
                .then().statusCode(404).body("motivo", is("EMPRESA_NO_ENCONTRADA"));
        given().contentType(ContentType.JSON).body(ubicacion(0, 0, 100))
                .put("/api/operator/companies/demo/desk-settings")
                .then().statusCode(401).body("motivo", is("OPERADOR_NO_AUTORIZADO"));
    }

    // ---------- Desde el panel (la ADMIN de la empresa) ----------

    @Test
    void laAdminActivaElModoEscritorioDesdeElPanel() {
        crearEmpresa("escritorio-e");
        String admin = sesionNueva("escritorio-e", "admin@escritorio-e.test");

        given().cookie("admin_session", admin).get("/api/admin/company/punch-settings")
                .then().statusCode(200).body("punchMode", is("TABLET")).body("latitude", nullValue());

        given().cookie("admin_session", admin).contentType(ContentType.JSON).body(ubicacion(-2.17, -79.92, 200))
                .put("/api/admin/company/desk-settings")
                .then().statusCode(200).body("punchMode", is("DESK")).body("radiusM", is(200));
        given().get("/api/empresas/escritorio-e").then().body("punchMode", is("DESK"));

        given().cookie("admin_session", admin).delete("/api/admin/company/desk-settings").then().statusCode(204);
        given().cookie("admin_session", admin).get("/api/admin/company/punch-settings")
                .then().statusCode(200).body("punchMode", is("TABLET"));
    }

    @Test
    void soloLaAdminConfiguraLaEmpresa() {
        crearEmpresa("escritorio-f");
        String admin = sesionNueva("escritorio-f", "admin@escritorio-f.test");
        String enlace = given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("name", "Lectura", "email", "lectura@escritorio-f.test", "role", "READER"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        String lectura = login("lectura@escritorio-f.test", CONTRASENA).getCookie("admin_session");

        given().cookie("admin_session", lectura).get("/api/admin/company/punch-settings")
                .then().statusCode(403).body("motivo", is("SIN_PERMISO"));
        given().cookie("admin_session", lectura).contentType(ContentType.JSON).body(ubicacion(0, 0, 100))
                .put("/api/admin/company/desk-settings").then().statusCode(403);
    }
}

