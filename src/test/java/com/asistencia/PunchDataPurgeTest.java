package com.asistencia;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.PurgePunchDataUseCase;
import com.asistencia.core.application.port.in.PurgePunchDataUseCase.CompanyPurge;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.asistencia.DeskPunchTest.LAT;
import static com.asistencia.DeskPunchTest.LNG;
import static com.asistencia.DeskPunchTest.empleado;
import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static com.asistencia.DeskPunchTest.marcar;
import static com.asistencia.DeskPunchTest.qrDeLaPc;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Borrado de fotos y ubicación: cada empresa con los días de SU aviso. La marca se queda, con el sello, y lo que se
 * decidió al marcar («fuera de zona») no cambia.
 */
@QuarkusTest
class PunchDataPurgeTest {

    @Inject
    TestClock reloj;

    @Inject
    AttendanceRules reglas;

    @Inject
    PurgePunchDataUseCase borrado;

    private LocalDate hoy() {
        return reglas.diaDe(reloj.instant());
    }

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    private static void publicar(String admin, int dias) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("text", "Aviso de {empresa}: fotos {dias} días.");
        cuerpo.put("retentionDays", dias);
        cuerpo.put("currentVersion", panel(admin).get("/api/admin/privacy").then().extract().path("version"));
        panel(admin).body(cuerpo).post("/api/admin/privacy").then().statusCode(200);
    }

    private static int idDeLaMarca(String admin, LocalDate dia, String codigo) {
        return panel(admin).get("/api/admin/punches?from=" + dia + "&to=" + dia).then().statusCode(200)
                .extract().path("find { it.employeeCode == '" + codigo + "' }.id");
    }

    @Test
    void cadaEmpresaBorraConLosDiasDeSuAvisoYLaMarcaSeQueda() {
        String adminA = empresaEnEscritorio("bp-a");
        String adminB = empresaEnEscritorio("bp-b");
        publicar(adminA, 30);   // A promete 30 días; B sigue con la plantilla base (90)

        DeskPunchTest.Empleado enLaOficina = empleado("bp-a", adminA, "A1");
        DeskPunchTest.Empleado lejos = empleado("bp-a", adminA, "A2");
        DeskPunchTest.Empleado deB = empleado("bp-b", adminB, "B1");
        marcar(enLaOficina, qrDeLaPc(enLaOficina), LAT, LNG).then().statusCode(200).body("fueraDeZona", is(false));
        marcar(lejos, qrDeLaPc(lejos), LAT + 0.01, LNG).then().statusCode(200).body("fueraDeZona", is(true));
        marcar(deB, qrDeLaPc(deB), LAT, LNG).then().statusCode(200);

        LocalDate dia = hoy();
        int marcaA1 = idDeLaMarca(adminA, dia, "A1");
        int marcaA2 = idDeLaMarca(adminA, dia, "A2");
        int marcaB1 = idDeLaMarca(adminB, dia, "B1");
        panel(adminA).get("/api/admin/punches/" + marcaA1 + "/photo").then().statusCode(200);

        // 40 días después: A pasó sus 30; B todavía no llega a 90
        reloj.adelantar(Duration.ofDays(40));
        List<CompanyPurge> resultado = borrado.borrarVencidos();
        assertTrue(resultado.stream().allMatch(r -> r.error() == null), resultado.toString());
        assertTrue(resultado.stream().anyMatch(r -> r.days() == 30 && r.punches() == 2), resultado.toString());

        // Las sesiones del panel vencieron en esos 40 días: entran de nuevo
        String panelA = AdminTestSupport.sesionNueva("bp-a", "rrhh2@bp-a.test");
        String panelB = AdminTestSupport.sesionNueva("bp-b", "rrhh2@bp-b.test");

        // A: sin foto ni coordenadas, con el sello. La de la oficina NO pasa a «fuera de zona»; la lejana lo sigue siendo
        panel(panelA).get("/api/admin/punches/" + marcaA1 + "/photo").then().statusCode(404);
        panel(panelA).get("/api/admin/punches?from=" + dia + "&to=" + dia).then().statusCode(200)
                .body("find { it.id == " + marcaA1 + " }.dataPurged", is(true))
                .body("find { it.id == " + marcaA1 + " }.withPhoto", is(false))
                .body("find { it.id == " + marcaA1 + " }.outOfZone", is(false))
                .body("find { it.id == " + marcaA1 + " }.type", is("ENTRADA"))
                .body("find { it.id == " + marcaA2 + " }.dataPurged", is(true))
                .body("find { it.id == " + marcaA2 + " }.outOfZone", is(true));
        panel(panelA).get("/api/admin/daily-report?date=" + dia).then().statusCode(200)
                .body("find { it.marcacionId == " + marcaA1 + " }.datosBorrados", is(true))
                .body("find { it.marcacionId == " + marcaA1 + " }.conFoto", is(false))
                .body("find { it.marcacionId == " + marcaA1 + " }.ubicacion.latitud", nullValue())
                .body("find { it.marcacionId == " + marcaA1 + " }.ubicacion.distanciaM", nullValue())
                .body("find { it.marcacionId == " + marcaA1 + " }.ubicacion.fueraDeZona", is(false))
                .body("find { it.marcacionId == " + marcaA1 + " }.sede", is("Oficina principal"));

        // B: intacta
        panel(panelB).get("/api/admin/punches/" + marcaB1 + "/photo").then().statusCode(200);
        panel(panelB).get("/api/admin/daily-report?date=" + dia).then()
                .body("find { it.marcacionId == " + marcaB1 + " }.datosBorrados", is(false))
                .body("find { it.marcacionId == " + marcaB1 + " }.ubicacion.latitud", is((float) LAT));

        // Otra pasada no vuelve a tocar lo ya borrado
        assertTrue(borrado.borrarVencidos().stream().noneMatch(r -> r.days() == 30 && r.punches() > 0));
    }

    @Test
    void lasMarcasRecientesNoSeTocan() {
        String admin = empresaEnEscritorio("bp-recientes");
        publicar(admin, 30);
        DeskPunchTest.Empleado ana = empleado("bp-recientes", admin, "A1");
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);
        int marca = idDeLaMarca(admin, hoy(), "A1");

        borrado.borrarVencidos();

        panel(admin).get("/api/admin/punches/" + marca + "/photo").then().statusCode(200);
        panel(admin).get("/api/admin/daily-report?date=" + hoy()).then()
                .body("find { it.marcacionId == " + marca + " }.datosBorrados", is(false));
    }
}
