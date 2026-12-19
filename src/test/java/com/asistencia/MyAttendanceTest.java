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
import java.time.YearMonth;
import java.util.ArrayList;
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
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** La app del empleado ve lo mismo que RR. HH., solo lo suyo y sin coordenadas. */
@QuarkusTest
class MyAttendanceTest {

    private static final String MIA = "/api/mi-asistencia";
    private static final List<String> TOTALES = List.of("workingDays", "attendedDays", "justifiedDays", "absentDays",
            "lateCount", "lateMinutes", "incompleteWorkdays");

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

    private static RequestSpecification app(DeskPunchTest.Empleado e) {
        return given().cookie("sesion", e.celular());
    }

    /** Entre las 17:00 y las 22:59: después de la salida (16:00) y lejos de la medianoche. */
    private void alAtardecer() {
        for (int i = 0; i < 24; i++) {
            int hora = reloj.instant().atZone(reglas.zonaHoraria()).getHour();
            if (hora >= 17 && hora <= 22) {
                return;
            }
            reloj.adelantar(Duration.ofHours(1));
        }
    }

    /** Todos los días de 08:00 a 16:00, con 5 minutos de gracia, desde hoy. */
    private void horario(String admin) {
        List<Map<String, Object>> dias = new ArrayList<>();
        for (DayOfWeek dia : DayOfWeek.values()) {
            dias.add(Map.of("day", dia.name(), "start", "08:00", "end", "16:00"));
        }
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("from", hoy().toString());
        cuerpo.put("toleranceMinutes", 5);
        cuerpo.put("days", dias);
        panel(admin).body(cuerpo).post("/api/admin/company/schedule").then().statusCode(200);
    }

    @Test
    void veLoMismoQueRrhh() {
        alAtardecer();
        String admin = empresaEnEscritorio("ma-igual");
        horario(admin);
        DeskPunchTest.Empleado ana = empleado("ma-igual", admin, "A1");
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("ENTRADA"));

        // Hoy: llegó tarde, y ya pasó su salida sin marcarla
        int tardeEnApp = app(ana).get(MIA + "/hoy").then().statusCode(200)
                .body("today.status", is("ASISTIO"))
                .body("today.minutesLate", greaterThan(0))
                .body("today.punches", hasSize(1))
                .body("today.punches[0].site", is("Oficina principal"))
                .body("notices", hasItem("FALTA_SALIDA"))
                .extract().path("today.minutesLate");
        int idAna = panel(admin).get("/api/admin/employees").then().extract().path("find { it.code == 'A1' }.id");
        int tardeEnPanel = panel(admin).get("/api/admin/lateness").then().statusCode(200)
                .extract().path("employees.find { it.employeeId == " + idAna + " }.minutesLate");
        assertEquals(tardeEnPanel, tardeEnApp);

        // El mes: los mismos totales que su fila en las novedades de nómina
        Map<String, Object> enApp = app(ana).get(MIA).then().statusCode(200)
                .body("controlled", is(true))
                .extract().path("totals");
        Map<String, Object> enPanel = panel(admin)
                .get("/api/admin/attendance-summary?from=" + hoy().withDayOfMonth(1) + "&to=" + hoy())
                .then().statusCode(200).extract().path("employees.find { it.code == 'A1' }");
        for (String total : TOTALES) {
            assertEquals(enPanel.get(total), enApp.get(total), total);
        }
    }

    @Test
    void soloLoSuyoSinCoordenadasNiNotas() {
        String admin = empresaEnEscritorio("ma-suyo");
        DeskPunchTest.Empleado ana = empleado("ma-suyo", admin, "A1");
        DeskPunchTest.Empleado beto = empleado("ma-suyo", admin, "B1");
        marcar(beto, qrDeLaPc(beto), LAT, LNG).then().statusCode(200);
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);
        int idAna = panel(admin).get("/api/admin/employees").then().extract().path("find { it.code == 'A1' }.id");
        int marcaAna = panel(admin).get("/api/admin/punches?from=" + hoy() + "&to=" + hoy() + "&employeeId=" + idAna)
                .then().extract().path("[0].id");

        // RR. HH. anula su marca y agrega una manual con nota: ella lo ve, con el motivo, pero sin la nota
        panel(admin).body(Map.of("punchId", marcaAna, "reason", "MARCO_POR_ERROR"))
                .post("/api/admin/punch-corrections/annulments").then().statusCode(204);
        Map<String, Object> manual = new HashMap<>();
        manual.put("employeeId", idAna);
        manual.put("date", hoy().toString());
        manual.put("time", "00:00");
        manual.put("type", "ENTRADA");
        manual.put("reason", "OLVIDO");
        manual.put("note", "Estaba en el médico");
        panel(admin).body(manual).post("/api/admin/punch-corrections/manual").then().statusCode(201);

        String cuerpo = app(ana).get(MIA).then().statusCode(200)
                .body("days.find { it.date == '" + hoy() + "' }.punches", hasSize(2))
                .body("days.find { it.date == '" + hoy() + "' }.punches.find { it.annulled }.reason",
                        is("MARCO_POR_ERROR"))
                .body("days.find { it.date == '" + hoy() + "' }.punches.find { it.origin == 'MANUAL' }.reason",
                        is("OLVIDO"))
                .extract().asString();
        assertThat(cuerpo, not(containsString("latitud")));
        assertThat(cuerpo, not(containsString("médico")));

        // Beto ve solo lo suyo: su única marca
        app(beto).get(MIA + "/hoy").then().statusCode(200)
                .body("today.punches", hasSize(1))
                .body("today.punches.annulled", everyItem(is(false)));
    }

    @Test
    void elMesEnCursoYLosDosAnteriores() {
        String admin = empresaEnEscritorio("ma-meses");
        DeskPunchTest.Empleado ana = empleado("ma-meses", admin, "A1");
        YearMonth actual = YearMonth.from(hoy());
        // Sin «mes», el actual: la app toma de aquí el mes (no del reloj del celular), como «AAAA-MM»
        app(ana).get(MIA).then().statusCode(200).body("month", is(actual.toString()));
        app(ana).get(MIA + "?mes=" + actual.minusMonths(2)).then().statusCode(200)
                .body("month", is(actual.minusMonths(2).toString()))
                .body("days", hasSize(actual.minusMonths(2).lengthOfMonth()))
                // antes de su ingreso no hay nada que contar
                .body("days.status", everyItem(is("NO_APLICA")));
        app(ana).get(MIA + "?mes=" + actual.minusMonths(3)).then().statusCode(400)
                .body("motivo", is("MES_NO_DISPONIBLE"));
        app(ana).get(MIA + "?mes=" + actual.plusMonths(1)).then().statusCode(400)
                .body("motivo", is("MES_NO_DISPONIBLE"));
        app(ana).get(MIA + "?mes=diciembre").then().statusCode(400).body("motivo", is("DATOS_NO_VALIDOS"));
        given().get(MIA).then().statusCode(401);
        given().get(MIA + "/hoy").then().statusCode(401);
    }
}
