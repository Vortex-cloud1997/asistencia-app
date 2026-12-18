package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.asistencia.AdminTestSupport.LLAVE_OPERADOR;
import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

/**
 * Feriados: el operador mantiene la lista nacional por año; cada empresa la copia y la ajusta. Valen hacia atrás y
 * cada cambio queda en la bitácora de la empresa (los del operador, globales, en ninguna).
 */
@QuarkusTest
class HolidaysTest {

    private static final String FERIADOS = "/api/admin/company/holidays";

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    private static RequestSpecification operador() {
        return given().header("X-Operator-Key", LLAVE_OPERADOR).contentType(ContentType.JSON);
    }

    @Test
    void laListaNacionalDe2027VieneCargadaYSeCopiaSinDuplicar() {
        operador().get("/api/operator/holiday-templates/2027").then().statusCode(200).body("$", hasSize(11))
                .body("[0].date", is("2027-01-01")).body("[10].name", is("Navidad"));

        String admin = empresaEnEscritorio("fe-copia");
        panel(admin).get(FERIADOS + "?year=2027").then().statusCode(200)
                .body("holidays", hasSize(0)).body("templateAvailable", is(true));

        panel(admin).post(FERIADOS + "/import?year=2027").then().statusCode(200)
                .body("added", is(11)).body("skipped", is(0));
        panel(admin).post(FERIADOS + "/import?year=2027").then().statusCode(200)
                .body("added", is(0)).body("skipped", is(11));   // repetirlo no duplica

        panel(admin).get(FERIADOS + "?year=2027").then()
                .body("holidays", hasSize(11)).body("holidays[0].origin", is("PLANTILLA"));
        panel(admin).get("/api/admin/audit?action=HOLIDAYS_IMPORTED").then()
                .body("$", hasSize(1)).body("[0].changes.added.after", is(11));
    }

    @Test
    void unAnioSinListaNacionalAvisaYSeLlenaAMano() {
        String admin = empresaEnEscritorio("fe-sin-lista");
        panel(admin).get(FERIADOS + "?year=2029").then().body("templateAvailable", is(false));
        panel(admin).post(FERIADOS + "/import?year=2029").then().statusCode(404)
                .body("motivo", is("PLANTILLA_DE_FERIADOS_NO_ENCONTRADA"));
    }

    @Test
    void laAdminAgregaCambiaYQuitaYTodoQuedaEnLaBitacora() {
        String admin = empresaEnEscritorio("fe-manual");
        int id = panel(admin).body(Map.of("date", "2026-11-03", "name", "Independencia de Cuenca")).post(FERIADOS)
                .then().statusCode(201).body("origin", is("MANUAL")).extract().path("id");   // fecha pasada: vale
        panel(admin).body(Map.of("date", "2026-11-03", "name", "Otro")).post(FERIADOS).then().statusCode(409)
                .body("motivo", is("FERIADO_YA_EXISTE"));
        panel(admin).body(Map.of("date", "2026-11-04", "name", " ")).post(FERIADOS).then().statusCode(400);

        panel(admin).body(Map.of("date", "2026-11-02", "name", "Independencia de Cuenca")).put(FERIADOS + "/" + id)
                .then().statusCode(200).body("date", is("2026-11-02"));
        panel(admin).delete(FERIADOS + "/" + id).then().statusCode(204);
        panel(admin).delete(FERIADOS + "/" + id).then().statusCode(404);

        panel(admin).get("/api/admin/audit?action=HOLIDAY_UPDATED").then()
                .body("[0].changes.date.before", is("2026-11-03")).body("[0].changes.date.after", is("2026-11-02"))
                .body("[0].changes.keySet()", is(java.util.Set.of("date")));   // el nombre no cambió
        panel(admin).get("/api/admin/audit?action=HOLIDAY_REMOVED").then().body("$", hasSize(1));
    }

    @Test
    void todosLosVenSoloLaAdminLosCambiaYOtraEmpresaNoLosVe() {
        String admin = empresaEnEscritorio("fe-roles");
        panel(admin).body(Map.of("date", "2027-04-12", "name", "Fundación de Cuenca")).post(FERIADOS)
                .then().statusCode(201);
        String correo = "lectora@fe-roles.test";
        String enlace = panel(admin).body(Map.of("name", "Lectora", "email", correo, "role", "READER"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        AdminTestSupport.activar(AdminTestSupport.tokenDe(enlace), AdminTestSupport.CONTRASENA).then().statusCode(204);
        String lectora = AdminTestSupport.login(correo, AdminTestSupport.CONTRASENA).getCookie("admin_session");

        panel(lectora).get(FERIADOS + "?year=2027").then().statusCode(200).body("holidays", hasSize(1));
        panel(lectora).body(Map.of("date", "2027-04-13", "name", "Otro")).post(FERIADOS).then().statusCode(403);
        panel(lectora).post(FERIADOS + "/import?year=2027").then().statusCode(403);

        String ajena = empresaEnEscritorio("fe-ajena");
        panel(ajena).get(FERIADOS + "?year=2027").then().body("holidays", hasSize(0));
    }

    @Test
    void elOperadorReemplazaLaListaDeUnAnioYNoApareceEnElHistorialDeNinguna() {
        List<Map<String, String>> lista = List.of(Map.of("date", "2031-12-25", "name", "Navidad"),
                Map.of("date", "2031-01-01", "name", "Año Nuevo"));
        operador().body(lista).put("/api/operator/holiday-templates/2031").then().statusCode(200)
                .body("[0].date", is("2031-01-01"));
        operador().body(List.of(Map.of("date", "2032-01-01", "name", "Año Nuevo")))
                .put("/api/operator/holiday-templates/2031").then().statusCode(400)
                .body("motivo", is("PLANTILLA_DE_FERIADOS_NO_VALIDA"));
        given().contentType(ContentType.JSON).body(lista).put("/api/operator/holiday-templates/2031").then()
                .statusCode(401);

        String admin = empresaEnEscritorio("fe-global");
        panel(admin).get("/api/admin/audit?action=HOLIDAY_TEMPLATE_REPLACED").then().body("$", hasSize(0));
    }
}
