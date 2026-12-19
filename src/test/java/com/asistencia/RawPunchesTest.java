package com.asistencia;

import com.asistencia.core.application.AttendanceRules;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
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
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

/** Marcaciones crudas: una por fila, sin cuentas, sin coordenadas ni notas, hasta 92 días. */
@QuarkusTest
class RawPunchesTest {

    private static final String CRUDAS = "/api/admin/punches";

    @Inject
    TestClock reloj;

    @Inject
    AttendanceRules reglas;

    private LocalDate hoy() {
        return reglas.diaDe(reloj.instant());
    }

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    private Response crudas(String sesion, LocalDate desde, LocalDate hasta, String filtros) {
        return panel(sesion).get(CRUDAS + "?from=" + desde + "&to=" + hasta + filtros);
    }

    private int alta(String admin, String codigo) {
        return panel(admin).body(Map.of("code", codigo, "name", "Empleado " + codigo, "punchMode", "TABLET",
                        "startDate", hoy().withDayOfMonth(1).toString())).post("/api/admin/employees").then()
                .statusCode(201).extract().path("id");
    }

    private void manual(String admin, int empleado, String tipo, String nota) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("employeeId", empleado);
        cuerpo.put("date", hoy().toString());
        cuerpo.put("time", "00:00");
        cuerpo.put("type", tipo);
        cuerpo.put("reason", "OLVIDO");
        cuerpo.put("note", nota);
        panel(admin).body(cuerpo).post("/api/admin/punch-corrections/manual").then().statusCode(201);
    }

    @Test
    void unaPorFilaSinCoordenadasNiNotasYLasAnuladasSoloSiSePiden() {
        String admin = empresaEnEscritorio("cr-lista");
        DeskPunchTest.Empleado ana = empleado("cr-lista", admin, "A1");
        int id = panel(admin).get("/api/admin/employees").then().extract().path("find { it.code == 'A1' }.id");
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("ENTRADA"));
        manual(admin, id, "SALIDA", "Estaba en el médico");

        String cuerpo = crudas(admin, hoy(), hoy(), "").then().statusCode(200)
                .body("$", hasSize(2))
                .body("employeeCode", everyItem(is("A1")))
                .body("find { it.origin == 'DESK' }.site", is("Oficina principal"))
                .body("find { it.origin == 'DESK' }.outOfZone", is(false))
                .body("find { it.origin == 'MANUAL' }.reason", is("OLVIDO"))
                .extract().asString();
        // Ni la ubicación del celular ni el texto libre de la corrección
        assertThat(cuerpo, not(containsString("latitud")));
        assertThat(cuerpo, not(containsString("médico")));

        int marcaQr = crudas(admin, hoy(), hoy(), "").then().extract().path("find { it.origin == 'DESK' }.id");
        panel(admin).body(Map.of("punchId", marcaQr, "reason", "MARCO_POR_ERROR"))
                .post("/api/admin/punch-corrections/annulments").then().statusCode(204);
        crudas(admin, hoy(), hoy(), "").then().body("$", hasSize(1)).body("[0].origin", is("MANUAL"));
        crudas(admin, hoy(), hoy(), "&includeAnnulled=true").then().body("$", hasSize(2))
                .body("find { it.id == " + marcaQr + " }.annulled", is(true))
                .body("find { it.id == " + marcaQr + " }.reason", is("MARCO_POR_ERROR"));
    }

    @Test
    void filtraPorEmpleadoYSoloDentroDeLaEmpresa() {
        String admin = empresaEnEscritorio("cr-filtro");
        int ana = alta(admin, "A1");
        int beto = alta(admin, "B1");
        manual(admin, ana, "ENTRADA", null);
        manual(admin, beto, "ENTRADA", null);

        crudas(admin, hoy(), hoy(), "").then().body("$", hasSize(2));
        crudas(admin, hoy(), hoy(), "&employeeId=" + beto).then().body("$", hasSize(1))
                .body("[0].employeeCode", is("B1"));

        String ajena = empresaEnEscritorio("cr-ajena");
        crudas(ajena, hoy(), hoy(), "").then().statusCode(200).body("$", hasSize(0));
        crudas(ajena, hoy(), hoy(), "&employeeId=" + ana).then().statusCode(404)
                .body("motivo", is("EMPLEADO_NO_ENCONTRADO"));
        int sedeAjena = panel(ajena).get("/api/admin/sites").then().extract().path("[0].id");
        crudas(admin, hoy(), hoy(), "&siteId=" + sedeAjena).then().statusCode(404)
                .body("motivo", is("SEDE_NO_ENCONTRADA"));
    }

    @Test
    void hastaNoventaYDosDiasYConFechas() {
        String admin = empresaEnEscritorio("cr-rango");
        crudas(admin, hoy().minusDays(91), hoy(), "").then().statusCode(200);
        crudas(admin, hoy().minusDays(92), hoy(), "").then().statusCode(400)
                .body("motivo", is("MARCACIONES_RANGO_NO_VALIDO"));
        crudas(admin, hoy(), hoy().minusDays(1), "").then().statusCode(400);
        panel(admin).get(CRUDAS).then().statusCode(400).body("motivo", is("MARCACIONES_RANGO_NO_VALIDO"));
    }

    @Test
    void lecturaTambienLasVe() {
        String empresa = "cr-lectura";
        String admin = empresaEnEscritorio(empresa);
        String correo = "gerencia@" + empresa + ".test";
        String enlace = panel(admin).body(Map.of("name", "Gerencia", "email", correo, "role", "READER"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        String lectora = login(correo, CONTRASENA).getCookie("admin_session");
        crudas(lectora, hoy(), hoy(), "").then().statusCode(200);
    }
}
