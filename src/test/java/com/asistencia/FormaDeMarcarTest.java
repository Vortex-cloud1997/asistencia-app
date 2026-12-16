package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.asistencia.AdminTestSupport.CONTRASENA;
import static com.asistencia.AdminTestSupport.activar;
import static com.asistencia.AdminTestSupport.login;
import static com.asistencia.AdminTestSupport.tokenDe;
import static com.asistencia.DeskPunchTest.LAT;
import static com.asistencia.DeskPunchTest.LNG;
import static com.asistencia.DeskPunchTest.empleado;
import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static com.asistencia.DeskPunchTest.marcar;
import static com.asistencia.DeskPunchTest.qrDeLaPc;
import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

/** Cada empleado marca de una sola forma (tablet o PC), y una empresa puede mezclar las dos. */
@QuarkusTest
class FormaDeMarcarTest {

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    private static int idDe(String admin, String codigo) {
        return panel(admin).get("/api/admin/employees").then().extract().path("find { it.code == '" + codigo + "' }.id");
    }

    @Test
    void unaEmpresaMezclaTabletYPcYElPerfilDiceComoMarcaCadaUno() {
        String admin = empresaEnEscritorio("fm-mezcla");
        DeskPunchTest.Empleado ana = empleado("fm-mezcla", admin, "A1");   // por defecto: desde su PC
        String temporal = panel(admin).body(Map.of("code", "T1", "name", "Sin PC", "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(201).extract().path("temporaryPin");

        panel(admin).get("/api/admin/employees").then()
                .body("find { it.code == 'A1' }.punchMode", is("DESK"))
                .body("find { it.code == 'T1' }.punchMode", is("TABLET"));
        given().cookie("sesion", ana.celular()).get("/api/yo").then().body("modo", is("DESK"));
        Response tablet = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", "fm-mezcla", "codigo", "T1", "pin", temporal)).post("/api/login");
        tablet.then().statusCode(200).body("modo", is("TABLET"));
        assertThat(tablet.getCookie("dispositivo"), nullValue());   // quien marca con tablet no registra celular

        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);
    }

    @Test
    void pasarAlguienAPcExigeQueSuSedeTengaUbicacion() {
        String empresa = "fm-sin-ubicacion";
        given().header("X-Operator-Key", AdminTestSupport.LLAVE_OPERADOR).contentType(ContentType.JSON)
                .body(Map.of("code", empresa, "name", "Empresa " + empresa)).post("/api/operator/companies")
                .then().statusCode(201);
        String admin = AdminTestSupport.sesionNueva(empresa, "admin@" + empresa + ".test");
        panel(admin).body(Map.of("code", "T1", "name", "Tablet")).post("/api/admin/employees").then().statusCode(201);
        int id = idDe(admin, "T1");
        panel(admin).get("/api/admin/employees").then().body("find { it.code == 'T1' }.punchMode", is("TABLET"));

        panel(admin).body(Map.of("punchMode", "DESK")).post("/api/admin/employees/" + id + "/punch-mode")
                .then().statusCode(409).body("motivo", is("SEDE_SIN_UBICACION"));
        panel(admin).body(Map.of()).post("/api/admin/employees/" + id + "/punch-mode")
                .then().statusCode(400);

        int principal = panel(admin).get("/api/admin/sites").then().extract().path("find { it.main }.id");
        panel(admin).body(Map.of("name", "Oficina principal", "latitude", LAT, "longitude", LNG, "radiusM", 150))
                .put("/api/admin/sites/" + principal).then().statusCode(200);
        panel(admin).body(Map.of("punchMode", "DESK")).post("/api/admin/employees/" + id + "/punch-mode")
                .then().statusCode(204);
        panel(admin).get("/api/admin/employees").then().body("find { it.code == 'T1' }.punchMode", is("DESK"));
    }

    @Test
    void lecturaNoCambiaComoMarcaNadie() {
        String admin = empresaEnEscritorio("fm-lectura");
        empleado("fm-lectura", admin, "A1");
        String enlace = panel(admin).body(Map.of("name", "Lectura", "email", "lectura@fm-lectura.test", "role", "READER"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        String lectura = login("lectura@fm-lectura.test", CONTRASENA).getCookie("admin_session");
        panel(lectura).body(Map.of("punchMode", "TABLET")).post("/api/admin/employees/" + idDe(admin, "A1") + "/punch-mode")
                .then().statusCode(403);
    }
}
