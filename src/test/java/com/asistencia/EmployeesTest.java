package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

/**
 * Módulo Empleados: alta con PIN temporal, cambio obligatorio, restablecer, baja y reactivación.
 * Cada prueba usa su propia administradora y sus propios códigos de empleado.
 */
@QuarkusTest
class EmployeesTest {

    private static final String IP = "192.0.2.150";

    @Test
    void conPinTemporalNoHayQrHastaDefinirElPropio() {
        String panel = AdminTestSupport.sesionNueva("demo", "emp-ciclo@demo.test");
        String temporal = crear(panel, "E101", "Empleada Ciclo", "Cajera").then().statusCode(201)
                .body("temporaryPin", matchesPattern("\\d{4}")).extract().path("temporaryPin");

        Response ingreso = login("E101", temporal);
        ingreso.then().statusCode(200).body("cambiarPin", is(true));
        String sesion = ingreso.getCookie("sesion");
        qr(sesion).then().statusCode(403).body("motivo", is("PIN_TEMPORAL"));

        definirPin(sesion, "1234").then().statusCode(400).body("motivo", is("PIN_NO_VALIDO"));
        definirPin(sesion, temporal).then().statusCode(400).body("motivo", is("PIN_NO_VALIDO"));
        String propio = distintoDe(temporal);
        definirPin(sesion, propio).then().statusCode(204);

        given().cookie("sesion", sesion).get("/api/yo").then().statusCode(200).body("cambiarPin", is(false));
        PrivacyTestSupport.aceptarAviso(sesion);
        qr(sesion).then().statusCode(200);
        definirPin(sesion, distintoDe(propio)).then().statusCode(409).body("motivo", is("PIN_YA_DEFINIDO"));
        login("E101", propio).then().statusCode(200).body("cambiarPin", is(false));
    }

    @Test
    void restablecerElPinCierraLaSesionDelCelular() {
        String panel = AdminTestSupport.sesionNueva("demo", "emp-reset@demo.test");
        Response creado = crear(panel, "E102", "Empleado Reset", null);
        int id = creado.path("id");
        String sesion = login("E102", creado.path("temporaryPin")).getCookie("sesion");
        String propio = "2580".equals(creado.path("temporaryPin")) ? "3691" : "2580";
        definirPin(sesion, propio).then().statusCode(204);

        String nuevoTemporal = given().cookie("admin_session", panel).post("/api/admin/employees/" + id + "/reset-pin")
                .then().statusCode(200).extract().path("temporaryPin");

        given().cookie("sesion", sesion).get("/api/yo").then().statusCode(401).body("motivo", is("SESION_REVOCADA"));
        login("E102", propio).then().statusCode(401);
        login("E102", nuevoTemporal).then().statusCode(200).body("cambiarPin", is(true));
    }

    @Test
    void unEmpleadoDadoDeBajaNoIngresaYAlReactivarloConservaSuPin() {
        String panel = AdminTestSupport.sesionNueva("demo", "emp-baja@demo.test");
        Response creado = crear(panel, "E103", "Empleado Baja", "Bodega");
        int id = creado.path("id");
        String temporal = creado.path("temporaryPin");

        given().cookie("admin_session", panel).post("/api/admin/employees/" + id + "/deactivate").then().statusCode(204);
        login("E103", temporal).then().statusCode(401).body("motivo", is("CREDENCIALES_INVALIDAS"));
        given().cookie("admin_session", panel).get("/api/admin/employees")
                .then().statusCode(200).body("find { it.code == 'E103' }.active", is(false));

        given().cookie("admin_session", panel).post("/api/admin/employees/" + id + "/reactivate").then().statusCode(204);
        login("E103", temporal).then().statusCode(200);
    }

    @Test
    void elCodigoEsUnicoEnLaEmpresaYSeValida() {
        String panel = AdminTestSupport.sesionNueva("demo", "emp-codigo@demo.test");
        crear(panel, "E104", "Primero", null).then().statusCode(201);
        crear(panel, "E104", "Repetido", null).then().statusCode(409).body("motivo", is("CODIGO_YA_REGISTRADO"));
        crear(panel, "con espacios", "Mal", null).then().statusCode(400).body("motivo", is("DATOS_NO_VALIDOS"));
        crear(panel, "E105", " ", null).then().statusCode(400).body("motivo", is("DATOS_NO_VALIDOS"));
    }

    @Test
    void laListaNoExponePinesYCadaEmpresaVeSoloLosSuyos() {
        String panelDemo = AdminTestSupport.sesionNueva("demo", "emp-lista@demo.test");
        int idDemo = crear(panelDemo, "E106", "Solo Demo", null).then().statusCode(201).extract().path("id");
        String panelBeta = AdminTestSupport.sesionNueva("beta", "emp-lista@beta.test");

        given().cookie("admin_session", panelDemo).get("/api/admin/employees")
                .then().statusCode(200).body("code", hasItem("E106")).body("[0].temporaryPin", nullValue())
                .body("[0].pinHash", nullValue());
        given().cookie("admin_session", panelBeta).get("/api/admin/employees")
                .then().statusCode(200).body("code", not(hasItem("E106"))).body("name", hasItem("Bruno Beta"));
        given().cookie("admin_session", panelBeta).post("/api/admin/employees/" + idDemo + "/reset-pin")
                .then().statusCode(404).body("motivo", is("EMPLEADO_NO_ENCONTRADO"));
        given().cookie("admin_session", panelBeta).post("/api/admin/employees/" + idDemo + "/deactivate")
                .then().statusCode(404);
    }

    @Test
    void sinSesionDelPanelNoHayAccesoAEmpleados() {
        given().get("/api/admin/employees").then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
    }

    // ---------- Ayudas ----------

    private static Response crear(String panel, String codigo, String nombre, String cargo) {
        Map<String, Object> cuerpo = cargo == null
                ? Map.of("code", codigo, "name", nombre)
                : Map.of("code", codigo, "name", nombre, "position", cargo);
        return given().cookie("admin_session", panel).contentType(ContentType.JSON).body(cuerpo)
                .post("/api/admin/employees");
    }

    private static Response login(String codigo, String pin) {
        return given().contentType(ContentType.JSON).header("X-Forwarded-For", IP)
                .body(Map.of("empresa", "demo", "codigo", codigo, "pin", pin))
                .post("/api/login");
    }

    private static Response qr(String sesion) {
        return given().cookie("sesion", sesion).header("X-Forwarded-For", IP).post("/api/qr/token");
    }

    private static Response definirPin(String sesion, String pin) {
        return given().cookie("sesion", sesion).contentType(ContentType.JSON).body(Map.of("pin", pin)).post("/api/pin");
    }

    /** Un PIN válido y no obvio, distinto del dado. */
    private static String distintoDe(String pin) {
        return "2580".equals(pin) ? "3691" : "2580";
    }
}
