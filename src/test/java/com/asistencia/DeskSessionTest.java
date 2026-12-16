package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static com.asistencia.AdminTestSupport.LLAVE_OPERADOR;
import static com.asistencia.AdminTestSupport.sesionNueva;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Modo escritorio: la PC tiene su propia sesión (cookie {@code sesion_pc}) y su propio vencimiento; no
 * reemplaza ni sirve como la del celular. Cada prueba usa su propia empresa.
 */
@QuarkusTest
class DeskSessionTest {

    private static final String PIN = "7395";

    @Inject
    TestClock reloj;

    private static RequestSpecification operador() {
        return given().header("X-Operator-Key", LLAVE_OPERADOR).contentType(ContentType.JSON);
    }

    /** Empresa en modo escritorio con un empleado que ya definió su PIN. Devuelve el código del empleado. */
    private static String empresaConEmpleado(String empresa) {
        operador().body(Map.of("code", empresa, "name", "Empresa " + empresa)).post("/api/operator/companies")
                .then().statusCode(201);
        operador().body(Map.of("latitude", -2.17, "longitude", -79.92, "radiusM", 150))
                .put("/api/operator/companies/" + empresa + "/desk-settings").then().statusCode(200);
        String admin = sesionNueva(empresa, "admin@" + empresa + ".test");
        String temporal = given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("code", "E1", "name", "Ana Escritorio")).post("/api/admin/employees")
                .then().statusCode(201).extract().path("temporaryPin");
        String pc = loginPc(empresa, "E1", temporal).then().statusCode(200).body("cambiarPin", is(true))
                .extract().cookie("sesion_pc");
        given().cookie("sesion_pc", pc).contentType(ContentType.JSON).body(Map.of("pin", PIN))
                .post("/api/escritorio/pin").then().statusCode(204);
        return "E1";
    }

    private static Response loginPc(String empresa, String codigo, String pin) {
        return given().contentType(ContentType.JSON).body(Map.of("empresa", empresa, "codigo", codigo, "pin", pin))
                .post("/api/escritorio/login");
    }

    private static Response loginCelular(String empresa, String codigo, String pin) {
        return given().contentType(ContentType.JSON).body(Map.of("empresa", empresa, "codigo", codigo, "pin", pin))
                .post("/api/login");
    }

    @Test
    void laPcEntregaUnQrQueRota() {
        String codigo = empresaConEmpleado("pc-qr");
        String pc = loginPc("pc-qr", codigo, PIN).then().statusCode(200).body("cambiarPin", is(false))
                .extract().cookie("sesion_pc");

        given().cookie("sesion_pc", pc).post("/api/escritorio/qr")
                .then().statusCode(200).body("token", notNullValue()).body("renovarEnSegundos", greaterThan(0));
        given().cookie("sesion_pc", pc).get("/api/escritorio/yo")
                .then().statusCode(200).body("nombre", is("Ana Escritorio")).body("empresa.punchMode", is("DESK"));
    }

    @Test
    void laPcYElCelularTienenSesionesSeparadas() {
        String codigo = empresaConEmpleado("pc-canales");
        String pc = loginPc("pc-canales", codigo, PIN).getCookie("sesion_pc");
        String celular = loginCelular("pc-canales", codigo, PIN).then().statusCode(200).extract().cookie("sesion");

        // Entrar en el celular no cerró la PC, ni al revés
        given().cookie("sesion_pc", pc).get("/api/escritorio/yo").then().statusCode(200);
        given().cookie("sesion", celular).get("/api/yo").then().statusCode(200);

        // Un segundo ingreso en la PC reemplaza solo la sesión de la PC
        String pc2 = loginPc("pc-canales", codigo, PIN).getCookie("sesion_pc");
        given().cookie("sesion_pc", pc).get("/api/escritorio/yo").then().statusCode(401).body("motivo", is("SESION_REEMPLAZADA"));
        given().cookie("sesion_pc", pc2).get("/api/escritorio/yo").then().statusCode(200);
        given().cookie("sesion", celular).get("/api/yo").then().statusCode(200);
    }

    @Test
    void unaCookieNoSirveEnElCanalDelOtro() {
        String codigo = empresaConEmpleado("pc-cruce");
        String pc = loginPc("pc-cruce", codigo, PIN).getCookie("sesion_pc");
        String celular = loginCelular("pc-cruce", codigo, PIN).getCookie("sesion");

        given().cookie("sesion", pc).get("/api/yo").then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
        given().cookie("sesion", pc).post("/api/qr/token").then().statusCode(401);
        given().cookie("sesion_pc", celular).post("/api/escritorio/qr").then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
    }

    @Test
    void conPinTemporalLaPcNoEntregaQr() {
        String empresa = "pc-temporal";
        operador().body(Map.of("code", empresa, "name", "Empresa " + empresa)).post("/api/operator/companies");
        operador().body(Map.of("latitude", 0, "longitude", 0, "radiusM", 100))
                .put("/api/operator/companies/" + empresa + "/desk-settings").then().statusCode(200);
        String admin = sesionNueva(empresa, "admin@" + empresa + ".test");
        String temporal = given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("code", "T1", "name", "Temporal")).post("/api/admin/employees")
                .then().statusCode(201).extract().path("temporaryPin");
        String pc = loginPc(empresa, "T1", temporal).getCookie("sesion_pc");

        given().cookie("sesion_pc", pc).post("/api/escritorio/qr").then().statusCode(403).body("motivo", is("PIN_TEMPORAL"));
    }

    @Test
    void quienMarcaConTabletNoEntraPorLaPc() {
        // Con un PIN errado, el error de siempre (no revela nada); con el correcto ya se puede decir por qué
        loginPc("demo", "0142", "9999").then().statusCode(401).body("motivo", is("CREDENCIALES_INVALIDAS"));
        loginPc("demo", "0142", "1234").then().statusCode(403).body("motivo", is("MARCA_CON_TABLET"));
    }

    @Test
    void laFormaPorDefectoDeLaEmpresaNoCambiaALosEmpleadosPeroPasarloATabletCierraSuPc() {
        String codigo = empresaConEmpleado("pc-vuelve");
        String pc = loginPc("pc-vuelve", codigo, PIN).getCookie("sesion_pc");

        // La empresa vuelve a la tablet como forma por defecto: el empleado sigue marcando desde su PC
        operador().delete("/api/operator/companies/pc-vuelve/desk-settings").then().statusCode(204);
        given().cookie("sesion_pc", pc).post("/api/escritorio/qr").then().statusCode(200);

        // A él lo pasan a la tablet: su sesión de la PC se cierra
        String admin = sesionNueva("pc-vuelve", "rrhh@pc-vuelve.test");
        int id = given().cookie("admin_session", admin).get("/api/admin/employees").then().extract()
                .path("find { it.code == '" + codigo + "' }.id");
        given().cookie("admin_session", admin).contentType(ContentType.JSON).body(Map.of("punchMode", "TABLET"))
                .post("/api/admin/employees/" + id + "/punch-mode").then().statusCode(204);
        given().cookie("sesion_pc", pc).post("/api/escritorio/qr").then().statusCode(401);
        loginPc("pc-vuelve", codigo, PIN).then().statusCode(403).body("motivo", is("MARCA_CON_TABLET"));
    }

    @Test
    void laSesionDeLaPcVenceALasOchoHorasYLaDelCelularNo() {
        String codigo = empresaConEmpleado("pc-vence");
        String pc = loginPc("pc-vence", codigo, PIN).getCookie("sesion_pc");
        String celular = loginCelular("pc-vence", codigo, PIN).getCookie("sesion");

        reloj.adelantar(Duration.ofHours(8).plusMinutes(1));

        given().cookie("sesion_pc", pc).post("/api/escritorio/qr").then().statusCode(401).body("motivo", is("SESION_VENCIDA"));
        given().cookie("sesion", celular).get("/api/yo").then().statusCode(200);
    }

    @Test
    void salirEnLaPcNoCierraElCelular() {
        String codigo = empresaConEmpleado("pc-salir");
        String pc = loginPc("pc-salir", codigo, PIN).getCookie("sesion_pc");
        String celular = loginCelular("pc-salir", codigo, PIN).getCookie("sesion");

        given().cookie("sesion_pc", pc).post("/api/escritorio/salir").then().statusCode(204);
        given().cookie("sesion_pc", pc).get("/api/escritorio/yo").then().statusCode(401);
        given().cookie("sesion", celular).get("/api/yo").then().statusCode(200);
    }
}
