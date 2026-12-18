package com.asistencia;

import com.asistencia.core.application.AttendanceRules;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.asistencia.AdminTestSupport.CONTRASENA;
import static com.asistencia.AdminTestSupport.login;
import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

/**
 * Ausencias de punta a punta: un día laborable sin marcas es ausencia, salvo feriado, permiso o fuera del empleo; y
 * las novedades del período suman. Horario de todo el día (00:00–23:59) para que el resultado no dependa de la hora.
 */
@QuarkusTest
class AbsencesTest {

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

    @Test
    void ausenciaFeriadoPermisoYBajaSeCuentanBienYSuman() {
        String empresa = "au-ausencias";
        String admin = empresaEnEscritorio(empresa);
        LocalDate dia0 = hoy();
        LocalDate dia1 = dia0.plusDays(1);
        List<Map<String, Object>> dias = new ArrayList<>();
        for (DayOfWeek d : DayOfWeek.values()) {
            dias.add(Map.of("day", d.name(), "start", "00:00", "end", "23:59"));
        }
        panel(admin).body(Map.of("from", dia0.toString(), "toleranceMinutes", 0, "days", dias))
                .post("/api/admin/company/schedule").then().statusCode(200);

        alta(admin, "A1", dia0);                       // no marca nunca
        int beto = alta(admin, "B1", dia0);            // vacaciones el día 0
        int caro = alta(admin, "C1", dia0);            // su último día es el día 0
        panel(admin).body(Map.of("employeeId", beto, "type", "VACACIONES", "from", dia0.toString(),
                "to", dia0.toString())).post("/api/admin/leaves").then().statusCode(201);
        panel(admin).post("/api/admin/employees/" + caro + "/deactivate?date=" + dia0).then().statusCode(204);
        panel(admin).body(Map.of("date", dia1.toString(), "name", "Fiesta de la ciudad"))
                .post("/api/admin/company/holidays").then().statusCode(201);

        // Al día siguiente: el día 0 ya terminó
        reloj.adelantar(Duration.ofDays(1));
        String sesion = login("admin@" + empresa + ".test", CONTRASENA).getCookie("admin_session");

        panel(sesion).queryParam("date", dia0.toString()).get("/api/admin/lateness").then().statusCode(200)
                .body("holiday", nullValue())
                .body("missing.code", is(List.of("A1", "C1")))
                .body("missing[0].absent", is(true))
                .body("justified", hasSize(1))
                .body("justified[0].code", is("B1"))
                .body("justified[0].leaveType", is("VACACIONES"));
        panel(sesion).queryParam("date", dia1.toString()).get("/api/admin/lateness").then().statusCode(200)
                .body("holiday", is("Fiesta de la ciudad"))
                .body("missing", hasSize(0));   // feriado: nadie queda ausente

        panel(sesion).queryParam("from", dia0.toString()).queryParam("to", dia1.toString())
                .get("/api/admin/attendance-summary").then().statusCode(200)
                .body("employees", hasSize(3))   // C1 está de baja, pero trabajó el día 0
                .body("employees.find { it.code == 'A1' }.workingDays", is(1))
                .body("employees.find { it.code == 'A1' }.absentDays", is(1))
                .body("employees.find { it.code == 'B1' }.workingDays", is(1))
                .body("employees.find { it.code == 'B1' }.justifiedDays", is(1))
                .body("employees.find { it.code == 'B1' }.absentDays", is(0))
                .body("employees.find { it.code == 'C1' }.active", is(false))
                .body("employees.find { it.code == 'C1' }.leftOn", is(dia0.toString()))
                .body("employees.find { it.code == 'C1' }.workingDays", is(1))   // el día 1 ya no trabajaba
                .body("employees.find { it.code == 'C1' }.absentDays", is(1));

        // Agregar un feriado hacia atrás borra la ausencia de ese día
        panel(sesion).body(Map.of("date", dia0.toString(), "name", "Feriado olvidado"))
                .post("/api/admin/company/holidays").then().statusCode(201);
        panel(sesion).queryParam("from", dia0.toString()).queryParam("to", dia1.toString())
                .get("/api/admin/attendance-summary").then()
                .body("employees.find { it.code == 'A1' }.workingDays", is(0))
                .body("employees.find { it.code == 'A1' }.absentDays", is(0));
    }
}
