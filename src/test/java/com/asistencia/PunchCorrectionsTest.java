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
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

/**
 * Corrección de marcaciones: la manual vale como una real y se ve distinta; la anulada se conserva tachada y deja de
 * contar; nadie corrige sus propias marcas si hay otra ADMIN.
 */
@QuarkusTest
class PunchCorrectionsTest {

    private static final String CORRECCIONES = "/api/admin/punch-corrections";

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

    private static int idDe(String admin, String codigo) {
        return panel(admin).get("/api/admin/employees").then().extract().path("find { it.code == '" + codigo + "' }.id");
    }

    private Response manual(String admin, int empleado, LocalDate dia, String hora, String tipo, String motivo) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("employeeId", empleado);
        cuerpo.put("date", dia.toString());
        cuerpo.put("time", hora);
        cuerpo.put("type", tipo);
        cuerpo.put("reason", motivo);
        return panel(admin).body(cuerpo).post(CORRECCIONES + "/manual");
    }

    private Response delDia(String admin, int empleado) {
        return panel(admin).queryParam("employeeId", empleado).queryParam("date", hoy().toString())
                .get(CORRECCIONES + "/day");
    }

    /** Otra persona con rol en la empresa, ya activada; devuelve su sesión. */
    private static String otra(String admin, String empresa, String nombre, String rol) {
        String correo = nombre.toLowerCase() + "@" + empresa + ".test";
        String enlace = panel(admin).body(Map.of("name", nombre, "email", correo, "role", rol))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        return login(correo, CONTRASENA).getCookie("admin_session");
    }

    @Test
    void laAnuladaSeConservaTachadaYDejaDeContarParaLaSiguienteMarca() {
        String admin = empresaEnEscritorio("co-anular");
        DeskPunchTest.Empleado ana = empleado("co-anular", admin, "A1");
        int id = idDe(admin, "A1");
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("ENTRADA"));
        int marca = delDia(admin, id).then().statusCode(200).extract().path("[0].id");

        panel(admin).body(Map.of("punchId", marca, "reason", "MARCO_POR_ERROR")).post(CORRECCIONES + "/annulments")
                .then().statusCode(204);
        panel(admin).body(Map.of("punchId", marca, "reason", "MARCO_POR_ERROR")).post(CORRECCIONES + "/annulments")
                .then().statusCode(409).body("motivo", is("MARCACION_YA_ANULADA"));
        delDia(admin, id).then().body("$", hasSize(1)).body("[0].annulled", is(true))
                .body("[0].reason", is("MARCO_POR_ERROR"));

        // La anulada no cuenta: la siguiente vuelve a ser ENTRADA (y no la frena el intervalo mínimo)
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("ENTRADA"));
        panel(admin).get("/api/admin/audit?action=PUNCH_ANNULLED").then().body("$", hasSize(1))
                .body("[0].employeeId", is(id)).body("[0].changes.punchType.before", is("ENTRADA"));
    }

    @Test
    void laManualValeComoRealSeVeComoManualYSoloDelMesEnCurso() {
        String admin = empresaEnEscritorio("co-manual");
        int beto = panel(admin).body(Map.of("code", "B1", "name", "Beto", "punchMode", "TABLET",
                "startDate", hoy().withDayOfMonth(1).toString())).post("/api/admin/employees").then().statusCode(201)
                .extract().path("id");

        manual(admin, beto, hoy(), "00:00", "ENTRADA", "OLVIDO").then().statusCode(201)
                .body("origin", is("MANUAL")).body("selfCorrection", is(false));
        delDia(admin, beto).then().body("[0].origin", is("MANUAL")).body("[0].reason", is("OLVIDO"));
        manual(admin, beto, hoy().plusDays(1), "08:00", "ENTRADA", "OLVIDO").then().statusCode(400);
        manual(admin, beto, hoy().withDayOfMonth(1).minusDays(1), "08:00", "ENTRADA", "OLVIDO").then().statusCode(400)
                .body("motivo", is("CORRECCION_FUERA_DEL_MES"));
        manual(admin, beto, hoy(), "00:00", "SALIDA", null).then().statusCode(400);   // sin motivo

        panel(admin).get("/api/admin/audit?action=PUNCH_ADDED_MANUAL").then().body("$", hasSize(1))
                .body("[0].changes.punchType.after", is("ENTRADA"))
                .body("[0].changes.reason.after", is("OLVIDO"));
    }

    @Test
    void nadieCorrigeSusPropiasMarcasSiHayOtraAdmin() {
        String empresa = "co-auto";
        String admin = empresaEnEscritorio(empresa);
        int ana = panel(admin).body(Map.of("code", "A1", "name", "Ana", "punchMode", "TABLET",
                "startDate", hoy().withDayOfMonth(1).toString())).post("/api/admin/employees").then().statusCode(201)
                .extract().path("id");
        int yo = panel(admin).get("/api/admin/administrators").then().extract()
                .path("find { it.email == 'admin@" + empresa + ".test' }.id");
        panel(admin).body(Map.of("employeeId", ana)).post("/api/admin/administrators/" + yo + "/employee")
                .then().statusCode(204);

        // Es la única ADMIN: se le permite, marcado como autocorrección
        manual(admin, ana, hoy(), "00:00", "ENTRADA", "OLVIDO").then().statusCode(201)
                .body("selfCorrection", is(true));

        // Con otra ADMIN activa ya no puede; la otra sí
        String otraAdmin = otra(admin, empresa, "Luisa", "ADMIN");
        manual(admin, ana, hoy(), "00:00", "SALIDA", "OLVIDO").then().statusCode(403)
                .body("motivo", is("AUTOCORRECCION_NO_PERMITIDA"));
        manual(otraAdmin, ana, hoy(), "00:00", "SALIDA", "OLVIDO").then().statusCode(201)
                .body("selfCorrection", is(false));

        int luisa = panel(admin).get("/api/admin/administrators").then().extract()
                .path("find { it.email == 'luisa@" + empresa + ".test' }.id");
        panel(admin).body(Map.of("employeeId", ana)).post("/api/admin/administrators/" + luisa + "/employee")
                .then().statusCode(409).body("motivo", is("EMPLEADO_YA_VINCULADO"));
        panel(admin).get("/api/admin/audit?action=ADMINISTRATOR_EMPLOYEE_LINKED").then().body("$", hasSize(1))
                .body("[0].changes.sameAsEmployee.after", is("A1 · Ana"));
    }

    @Test
    void nadieSeDesvinculaParaCorregirse() {
        String empresa = "co-desvinc";
        String admin = empresaEnEscritorio(empresa);
        int ana = panel(admin).body(Map.of("code", "A1", "name", "Ana", "punchMode", "TABLET",
                "startDate", hoy().withDayOfMonth(1).toString())).post("/api/admin/employees").then().statusCode(201)
                .extract().path("id");
        int beto = panel(admin).body(Map.of("code", "B1", "name", "Beto", "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(201).extract().path("id");
        int yo = panel(admin).get("/api/admin/administrators").then().extract()
                .path("find { it.email == 'admin@" + empresa + ".test' }.id");
        String vinculo = "/api/admin/administrators/" + yo + "/employee";
        String otraAdmin = otra(admin, empresa, "Luisa", "ADMIN");

        // Vincularse a sí misma sí (endurece el control)…
        panel(admin).body(Map.of("employeeId", ana)).post(vinculo).then().statusCode(204);
        // …pero no quitárselo ni cambiarlo: así no se esquiva la regla de autocorrección
        Map<String, Object> sinEmpleado = new HashMap<>();
        sinEmpleado.put("employeeId", null);
        panel(admin).body(sinEmpleado).post(vinculo).then().statusCode(409).body("motivo", is("VINCULO_PROPIO"));
        panel(admin).body(Map.of("employeeId", beto)).post(vinculo).then().statusCode(409)
                .body("motivo", is("VINCULO_PROPIO"));
        manual(admin, ana, hoy(), "00:00", "ENTRADA", "OLVIDO").then().statusCode(403)
                .body("motivo", is("AUTOCORRECCION_NO_PERMITIDA"));

        // Otra ADMIN sí puede cambiarlo (y queda en el historial)
        panel(otraAdmin).body(sinEmpleado).post(vinculo).then().statusCode(204);
        panel(admin).get("/api/admin/audit?action=ADMINISTRATOR_EMPLOYEE_LINKED").then().body("$", hasSize(2));
    }

    @Test
    void soporteYLecturaVenPeroNoCorrigen() {
        String empresa = "co-roles";
        String admin = empresaEnEscritorio(empresa);
        int ana = panel(admin).body(Map.of("code", "A1", "name", "Ana", "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(201).extract().path("id");
        for (String rol : new String[] {"SUPPORT", "READER"}) {
            String sesion = otra(admin, empresa, "Rol" + rol, rol);
            delDia(sesion, ana).then().statusCode(200);
            manual(sesion, ana, hoy(), "00:00", "ENTRADA", "OLVIDO").then().statusCode(403);
        }
        String ajena = empresaEnEscritorio("co-ajena");
        delDia(ajena, ana).then().statusCode(404);
    }
}
