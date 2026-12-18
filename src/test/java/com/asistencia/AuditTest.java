package com.asistencia;

import com.asistencia.core.application.AttendanceRules;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

/**
 * Bitácora completa: cada acción de escritura del panel y del operador deja su fila, con el empleado afectado cuando
 * lo hay, y nunca datos sensibles. El historial se filtra por acción, empleado y fechas.
 */
@QuarkusTest
class AuditTest {

    private static final String HISTORIAL = "/api/admin/audit";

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

    private static int alta(String admin, String codigo) {
        return panel(admin).body(Map.of("code", codigo, "name", "Empleado " + codigo, "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(201).extract().path("id");
    }

    @Test
    void elOperadorFirmaComoOperadorEnLaBitacoraDeLaEmpresa() {
        String admin = empresaEnEscritorio("au-operador");
        panel(admin).get(HISTORIAL).then().statusCode(200)
                .body("action", hasItems("COMPANY_CREATED", "DESK_MODE_CONFIGURED", "ADMINISTRATOR_CREATED"))
                .body("find { it.action == 'COMPANY_CREATED' }.actorType", is("OPERATOR"))
                .body("find { it.action == 'COMPANY_CREATED' }.changes.code.after", is("au-operador"))
                .body("find { it.action == 'DESK_MODE_CONFIGURED' }.changes.punchMode.after", is("DESK"));
    }

    @Test
    void cadaCambioDeUnEmpleadoQuedaConSuIdYSePuedeFiltrarPorEl() {
        String admin = empresaEnEscritorio("au-empleado");
        int ana = alta(admin, "A1");
        int beto = alta(admin, "B1");
        int sur = panel(admin).body(Map.of("name", "Oficina sur")).post("/api/admin/sites")
                .then().statusCode(201).extract().path("id");

        panel(admin).post("/api/admin/employees/" + ana + "/reset-pin").then().statusCode(200);
        panel(admin).body(Map.of("siteId", sur)).post("/api/admin/employees/" + ana + "/site").then().statusCode(204);
        panel(admin).post("/api/admin/employees/" + ana + "/deactivate").then().statusCode(204);
        panel(admin).post("/api/admin/employees/" + ana + "/reactivate").then().statusCode(204);

        panel(admin).get(HISTORIAL + "?employeeId=" + ana).then().statusCode(200)
                .body("action", is(List.of("EMPLOYEE_REACTIVATED", "EMPLOYEE_DEACTIVATED", "EMPLOYEE_SITE_CHANGED",
                        "EMPLOYEE_PIN_RESET", "EMPLOYEE_CREATED")))
                .body("employeeId", everyItem(is(ana)))
                .body("[0].changes.employee.after", is("A1 · Empleado A1"))
                .body("[2].changes.site.after", is("Oficina sur"))
                .body("[3].changes.keySet()", is(Set.of("employee")));   // el PIN nunca queda en la bitácora
        panel(admin).get(HISTORIAL + "?employeeId=" + beto).then().body("action", is(List.of("EMPLOYEE_CREATED")));

        // Sin cambios no hay fila: volver a la misma sede
        panel(admin).body(Map.of("siteId", sur)).post("/api/admin/employees/" + ana + "/site").then().statusCode(204);
        panel(admin).get(HISTORIAL + "?action=EMPLOYEE_SITE_CHANGED").then().body("$", hasSize(1));
    }

    @Test
    void elTeletrabajoQuedaConElEmpleadoAunqueSeQuiteElPeriodo() {
        String admin = empresaEnEscritorio("au-teletrabajo");
        int ana = alta(admin, "A1");
        int periodo = panel(admin).body(Map.of("employeeId", ana, "from", hoy().toString(), "to", hoy().plusDays(2).toString()))
                .post("/api/admin/remote-work").then().statusCode(201).extract().path("id");
        panel(admin).delete("/api/admin/remote-work/" + periodo).then().statusCode(204);

        panel(admin).get(HISTORIAL + "?employeeId=" + ana + "&action=REMOTE_WORK_REMOVED").then()
                .body("$", hasSize(1))
                .body("[0].entityId", is(periodo))
                .body("[0].changes.from.before", is(hoy().toString()))
                .body("[0].changes.to.before", is(hoy().plusDays(2).toString()));
    }

    @Test
    void sedesYAccesosAlPanelQuedanSinGuardarEnlaces() {
        String admin = empresaEnEscritorio("au-accesos");
        int sede = panel(admin).body(Map.of("name", "Oficina este")).post("/api/admin/sites")
                .then().statusCode(201).extract().path("id");
        panel(admin).body(Map.of("name", "Oficina oriente")).put("/api/admin/sites/" + sede).then().statusCode(200);
        panel(admin).post("/api/admin/sites/" + sede + "/deactivate").then().statusCode(204);

        int lectora = panel(admin).body(Map.of("name", "Lectora", "email", "lectora@au-accesos.test", "role", "READER"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("id");
        panel(admin).body(Map.of("role", "SUPPORT")).post("/api/admin/administrators/" + lectora + "/role")
                .then().statusCode(204);
        String enlace = panel(admin).post("/api/admin/administrators/" + lectora + "/access-link").then().statusCode(201)
                .extract().path("link");

        panel(admin).get(HISTORIAL + "?action=SITE_UPDATED").then()
                .body("[0].changes.name.before", is("Oficina este")).body("[0].changes.name.after", is("Oficina oriente"));
        panel(admin).get(HISTORIAL + "?action=SITE_DEACTIVATED").then().body("[0].changes.site.after", is("Oficina oriente"));
        panel(admin).get(HISTORIAL + "?action=ADMINISTRATOR_ROLE_CHANGED").then()
                .body("[0].changes.role.before", is("READER")).body("[0].changes.role.after", is("SUPPORT"));
        panel(admin).get(HISTORIAL + "?action=ADMINISTRATOR_ACCESS_LINK_ISSUED").then()
                .body("[0].changes.purpose.after", is("ACTIVATE"))
                .body("[0].employeeId", nullValue());
        panel(admin).get(HISTORIAL).then().body(not(containsString(enlace)));   // el enlace nunca
    }

    @Test
    void losFiltrosDeFechaTienenUnLimiteYUnaAccionMalEscritaSeRechaza() {
        String admin = empresaEnEscritorio("au-filtros");
        String hoy = hoy().toString();
        panel(admin).get(HISTORIAL + "?from=" + hoy + "&to=" + hoy).then().statusCode(200)
                .body("action", hasItems("COMPANY_CREATED"));
        panel(admin).get(HISTORIAL + "?from=" + hoy().plusDays(1) + "&to=" + hoy().plusDays(1)).then().statusCode(200)
                .body("$", hasSize(0));
        panel(admin).get(HISTORIAL + "?from=" + hoy + "&to=" + hoy().plusMonths(3).plusDays(1)).then().statusCode(400)
                .body("motivo", is("HISTORIAL_FILTRO_NO_VALIDO"));
        panel(admin).get(HISTORIAL + "?from=" + hoy + "&to=" + hoy().minusDays(1)).then().statusCode(400);
        panel(admin).get(HISTORIAL + "?action=borrar todo").then().statusCode(400);
    }

    @Test
    void unaEmpresaNoVeLaBitacoraDeOtraAunqueFiltrePorSuEmpleado() {
        String propia = empresaEnEscritorio("au-propia");
        int ana = alta(propia, "A1");
        String ajena = empresaEnEscritorio("au-ajena");
        panel(ajena).get(HISTORIAL + "?employeeId=" + ana).then().statusCode(200).body("$", hasSize(0));
    }
}
