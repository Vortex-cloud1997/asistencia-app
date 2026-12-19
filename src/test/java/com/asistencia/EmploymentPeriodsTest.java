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

import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

/**
 * Períodos laborales: el alta abre uno con su fecha de ingreso; la baja lo cierra en su último día; el reingreso
 * abre otro (o reabre el mismo si no hubo hueco). Nunca se sobrescriben.
 */
@QuarkusTest
class EmploymentPeriodsTest {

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

    private static Response alta(String admin, String codigo, LocalDate ingreso) {
        Map<String, Object> cuerpo = new HashMap<>(Map.of("code", codigo, "name", "Empleado " + codigo,
                "punchMode", "TABLET"));
        cuerpo.put("startDate", ingreso == null ? null : ingreso.toString());
        return panel(admin).body(cuerpo).post("/api/admin/employees");
    }

    private static Response periodos(String admin, int id) {
        return panel(admin).get("/api/admin/employees/" + id + "/employment-periods");
    }

    @Test
    void elAltaAbreSuPeriodoDesdeLaFechaDeIngreso() {
        String admin = empresaEnEscritorio("pl-alta");
        int ana = alta(admin, "A1", hoy().minusDays(10)).then().statusCode(201).extract().path("id");
        int beto = alta(admin, "B1", null).then().statusCode(201).extract().path("id");

        periodos(admin, ana).then().statusCode(200)
                .body("$", hasSize(1)).body("[0].from", is(hoy().minusDays(10).toString())).body("[0].to", nullValue());
        periodos(admin, beto).then().body("[0].from", is(hoy().toString()));   // sin fecha: hoy
        panel(admin).get("/api/admin/employees").then()
                .body("find { it.code == 'A1' }.employedSince", is(hoy().minusDays(10).toString()))
                .body("find { it.code == 'A1' }.leftOn", nullValue());
        panel(admin).get("/api/admin/audit?employeeId=" + ana + "&action=EMPLOYEE_CREATED").then()
                .body("[0].changes.startDate.after", is(hoy().minusDays(10).toString()));
    }

    @Test
    void unaFechaDeIngresoFueraDeRangoNoCreaNada() {
        String admin = empresaEnEscritorio("pl-rango");
        alta(admin, "A1", hoy().plusDays(61)).then().statusCode(400).body("motivo", is("FECHA_DE_INGRESO_NO_VALIDA"));
        alta(admin, "A1", hoy().minusDays(367)).then().statusCode(400);
        alta(admin, "A1", hoy()).then().statusCode(201);   // el código quedó libre: la transacción se deshizo
    }

    @Test
    void laBajaCierraElPeriodoEnSuUltimoDiaYNoSeRepite() {
        String admin = empresaEnEscritorio("pl-baja");
        int ana = alta(admin, "A1", hoy().minusDays(30)).then().statusCode(201).extract().path("id");

        panel(admin).post("/api/admin/employees/" + ana + "/deactivate?date=" + hoy().plusDays(1)).then().statusCode(400)
                .body("motivo", is("FECHA_DE_BAJA_NO_VALIDA"));
        panel(admin).post("/api/admin/employees/" + ana + "/deactivate?date=" + hoy().minusDays(31)).then().statusCode(400);
        panel(admin).post("/api/admin/employees/" + ana + "/deactivate?date=" + hoy().minusDays(1)).then().statusCode(204);
        panel(admin).post("/api/admin/employees/" + ana + "/deactivate").then().statusCode(409)
                .body("motivo", is("EMPLEADO_YA_DE_BAJA"));

        periodos(admin, ana).then().body("$", hasSize(1)).body("[0].to", is(hoy().minusDays(1).toString()));
        panel(admin).get("/api/admin/employees").then()
                .body("find { it.code == 'A1' }.active", is(false))
                .body("find { it.code == 'A1' }.leftOn", is(hoy().minusDays(1).toString()));
        panel(admin).get("/api/admin/audit?action=EMPLOYEE_DEACTIVATED").then()
                .body("[0].changes.endDate.after", is(hoy().minusDays(1).toString()));
    }

    @Test
    void elReingresoConHuecoAbreOtroPeriodoYSinHuecoReabreElMismo() {
        String admin = empresaEnEscritorio("pl-reingreso");
        int ana = alta(admin, "A1", hoy().minusDays(60)).then().statusCode(201).extract().path("id");
        panel(admin).post("/api/admin/employees/" + ana + "/deactivate?date=" + hoy().minusDays(40)).then().statusCode(204);
        panel(admin).post("/api/admin/employees/" + ana + "/reactivate?date=" + hoy().minusDays(10)).then().statusCode(204);
        panel(admin).post("/api/admin/employees/" + ana + "/reactivate").then().statusCode(409)
                .body("motivo", is("EMPLEADO_YA_ACTIVO"));

        periodos(admin, ana).then().body("$", hasSize(2))
                .body("[0].from", is(hoy().minusDays(60).toString())).body("[0].to", is(hoy().minusDays(40).toString()))
                .body("[1].from", is(hoy().minusDays(10).toString())).body("[1].to", nullValue());

        // Baja por error y corrección en el acto: se reabre el mismo período
        int beto = alta(admin, "B1", hoy().minusDays(5)).then().statusCode(201).extract().path("id");
        panel(admin).post("/api/admin/employees/" + beto + "/deactivate").then().statusCode(204);
        panel(admin).post("/api/admin/employees/" + beto + "/reactivate").then().statusCode(204);
        periodos(admin, beto).then().body("$", hasSize(1))
                .body("[0].from", is(hoy().minusDays(5).toString())).body("[0].to", nullValue());
    }

    @Test
    void otraEmpresaNoVeElHistorialLaboral() {
        String propia = empresaEnEscritorio("pl-propia");
        int ana = alta(propia, "A1", null).then().statusCode(201).extract().path("id");
        String ajena = empresaEnEscritorio("pl-ajena");
        periodos(ajena, ana).then().statusCode(404);
    }

    // ---------- Corregir las fechas de un período ----------

    private static Response corregir(String admin, int empleado, int periodo, LocalDate desde, LocalDate hasta) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("from", desde == null ? null : desde.toString());
        cuerpo.put("to", hasta == null ? null : hasta.toString());
        return panel(admin).body(cuerpo).put("/api/admin/employees/" + empleado + "/employment-periods/" + periodo);
    }

    @Test
    void seCorrigeElIngresoYQuedaEnElHistorial() {
        String admin = empresaEnEscritorio("pl-corr");
        int ana = alta(admin, "A1", hoy().minusDays(10)).then().statusCode(201).extract().path("id");
        int periodo = periodos(admin, ana).then().extract().path("[0].id");

        corregir(admin, ana, periodo, hoy().minusDays(20), null).then().statusCode(200)
                .body("$", hasSize(1)).body("[0].from", is(hoy().minusDays(20).toString()))
                .body("[0].to", nullValue());
        panel(admin).get("/api/admin/employees").then()
                .body("find { it.code == 'A1' }.employedSince", is(hoy().minusDays(20).toString()));
        panel(admin).get("/api/admin/audit?employeeId=" + ana + "&action=EMPLOYMENT_PERIOD_CORRECTED").then()
                .body("$", hasSize(1))
                .body("[0].changes.startDate.before", is(hoy().minusDays(10).toString()))
                .body("[0].changes.startDate.after", is(hoy().minusDays(20).toString()));

        // Las mismas fechas: nada que corregir ni que auditar
        corregir(admin, ana, periodo, hoy().minusDays(20), null).then().statusCode(200);
        panel(admin).get("/api/admin/audit?employeeId=" + ana + "&action=EMPLOYMENT_PERIOD_CORRECTED").then()
                .body("$", hasSize(1));
        // El abierto sigue abierto: para cerrarlo está la baja
        corregir(admin, ana, periodo, hoy().minusDays(20), hoy()).then().statusCode(400)
                .body("motivo", is("FECHA_DE_BAJA_NO_VALIDA"));
    }

    @Test
    void noDejaFueraUnaJornadaYaMarcada() {
        String admin = empresaEnEscritorio("pl-marcas");
        DeskPunchTest.Empleado ana = DeskPunchTest.empleado("pl-marcas", admin, "A1");   // ingresa hoy
        DeskPunchTest.marcar(ana, DeskPunchTest.qrDeLaPc(ana), DeskPunchTest.LAT, DeskPunchTest.LNG)
                .then().statusCode(200);
        int id = panel(admin).get("/api/admin/employees").then().extract().path("find { it.code == 'A1' }.id");
        int periodo = periodos(admin, id).then().extract().path("[0].id");

        // Marcó hoy: su ingreso no puede pasar a mañana…
        corregir(admin, id, periodo, hoy().plusDays(1), null).then().statusCode(409)
                .body("motivo", is("PERIODO_LABORAL_DEJA_MARCAS"));
        // …pero sí correrse hacia atrás
        corregir(admin, id, periodo, hoy().minusDays(3), null).then().statusCode(200);
    }

    @Test
    void soloLaAdminYSoloEnSuEmpresa() {
        String empresa = "pl-permisos";
        String admin = empresaEnEscritorio(empresa);
        int ana = alta(admin, "A1", hoy().minusDays(10)).then().statusCode(201).extract().path("id");
        int periodo = periodos(admin, ana).then().extract().path("[0].id");

        String correo = "soporte@" + empresa + ".test";
        String enlace = panel(admin).body(Map.of("name", "Soporte", "email", correo, "role", "SUPPORT"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        AdminTestSupport.activar(AdminTestSupport.tokenDe(enlace), AdminTestSupport.CONTRASENA).then().statusCode(204);
        String soporte = AdminTestSupport.login(correo, AdminTestSupport.CONTRASENA).getCookie("admin_session");
        corregir(soporte, ana, periodo, hoy().minusDays(12), null).then().statusCode(403);

        String ajena = empresaEnEscritorio("pl-corr-ajena");
        corregir(ajena, ana, periodo, hoy().minusDays(12), null).then().statusCode(404);
        corregir(admin, ana, 999_999, hoy().minusDays(12), null).then().statusCode(404)
                .body("motivo", is("PERIODO_LABORAL_NO_ENCONTRADO"));
    }
}
