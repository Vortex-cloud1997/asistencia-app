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
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

/** Permisos: la ADMIN los registra (aprobados) y los anula; nunca se borran ni se cruzan. */
@QuarkusTest
class LeavesTest {

    private static final String PERMISOS = "/api/admin/leaves";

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

    private static int alta(String admin, String codigo, LocalDate ingreso) {
        return panel(admin).body(Map.of("code", codigo, "name", "Empleado " + codigo, "punchMode", "TABLET",
                "startDate", ingreso.toString())).post("/api/admin/employees").then().statusCode(201).extract().path("id");
    }

    private static Response registrar(String admin, int empleado, String tipo, LocalDate desde, LocalDate hasta,
                                      String nota) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("employeeId", empleado);
        cuerpo.put("type", tipo);
        cuerpo.put("from", desde.toString());
        cuerpo.put("to", hasta.toString());
        cuerpo.put("note", nota);
        return panel(admin).body(cuerpo).post(PERMISOS);
    }

    @Test
    void seRegistraAprobadoInclusoHaciaAtrasYNoSeCruza() {
        String admin = empresaEnEscritorio("pe-registro");
        int ana = alta(admin, "A1", hoy().minusDays(60));
        registrar(admin, ana, "PERMISO_MEDICO", hoy().minusDays(10), hoy().minusDays(8), "Reposo").then().statusCode(201)
                .body("status", is("APROBADO")).body("type", is("PERMISO_MEDICO"));
        registrar(admin, ana, "VACACIONES", hoy().minusDays(8), hoy().plusDays(3), null).then().statusCode(409)
                .body("motivo", is("PERMISO_SE_CRUZA"));
        registrar(admin, ana, "VACACIONES", hoy().plusDays(1), hoy().minusDays(1), null).then().statusCode(400)
                .body("motivo", is("PERMISO_NO_VALIDO"));

        panel(admin).get(PERMISOS + "?employeeId=" + ana).then().statusCode(200).body("$", hasSize(1));
    }

    @Test
    void noPuedeCaerFueraDeSuTiempoEnLaEmpresa() {
        String admin = empresaEnEscritorio("pe-empleo");
        int ana = alta(admin, "A1", hoy().minusDays(5));
        registrar(admin, ana, "VACACIONES", hoy().minusDays(7), hoy(), null).then().statusCode(400)
                .body("motivo", is("PERMISO_FUERA_DEL_EMPLEO"));
    }

    @Test
    void anularloNoLoBorraYLaBitacoraNoGuardaLaObservacion() {
        String admin = empresaEnEscritorio("pe-anular");
        int ana = alta(admin, "A1", hoy().minusDays(30));
        int id = registrar(admin, ana, "CALAMIDAD", hoy().minusDays(3), hoy().minusDays(2), "Dato privado")
                .then().statusCode(201).extract().path("id");
        panel(admin).post(PERMISOS + "/" + id + "/cancel").then().statusCode(204);
        panel(admin).post(PERMISOS + "/" + id + "/cancel").then().statusCode(409).body("motivo", is("PERMISO_YA_ANULADO"));

        panel(admin).get(PERMISOS + "?employeeId=" + ana).then().body("[0].status", is("ANULADO"));
        // Anulado ya no se cruza: se puede volver a registrar esas fechas
        registrar(admin, ana, "VACACIONES", hoy().minusDays(3), hoy().minusDays(2), null).then().statusCode(201);

        panel(admin).get("/api/admin/audit?employeeId=" + ana + "&action=LEAVE_CANCELLED").then()
                .body("$", hasSize(1)).body("[0].changes.leaveType.after", is("CALAMIDAD"));
        panel(admin).get("/api/admin/audit?employeeId=" + ana).then().body(not(containsString("Dato privado")));
    }

    @Test
    void soloLaAdminLosRegistraYOtraEmpresaNoLosVe() {
        String admin = empresaEnEscritorio("pe-roles");
        int ana = alta(admin, "A1", hoy().minusDays(30));
        String correo = "soporte@pe-roles.test";
        String enlace = panel(admin).body(Map.of("name", "Soporte", "email", correo, "role", "SUPPORT"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        AdminTestSupport.activar(AdminTestSupport.tokenDe(enlace), AdminTestSupport.CONTRASENA).then().statusCode(204);
        String soporte = AdminTestSupport.login(correo, AdminTestSupport.CONTRASENA).getCookie("admin_session");

        panel(soporte).get(PERMISOS + "?employeeId=" + ana).then().statusCode(200);
        registrar(soporte, ana, "VACACIONES", hoy(), hoy(), null).then().statusCode(403);

        String ajena = empresaEnEscritorio("pe-ajena");
        panel(ajena).get(PERMISOS + "?employeeId=" + ana).then().statusCode(404);
        registrar(ajena, ana, "VACACIONES", hoy(), hoy(), null).then().statusCode(404);
    }
}
