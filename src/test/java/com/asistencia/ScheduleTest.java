package com.asistencia;

import com.asistencia.core.application.AttendanceRules;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;

/**
 * Horario de la empresa por versiones (desde hoy o una fecha futura) y atrasos calculados en el backend, con la
 * tolerancia como gracia: el atraso se cuenta desde que termina.
 */
@QuarkusTest
class ScheduleTest {

    private static final String HORARIO = "/api/admin/company/schedule";

    @Inject
    TestClock reloj;

    @Inject
    AttendanceRules reglas;

    private LocalDate hoy() {
        return reglas.diaDe(reloj.instant());
    }

    /** La hora local de ahora, sin segundos. Lejos de la medianoche, para que «hace 10 minutos» sea del mismo día. */
    private LocalTime ahora() {
        LocalTime hora = reloj.instant().atZone(reglas.zonaHoraria()).toLocalTime();
        if (hora.isBefore(LocalTime.of(0, 30))) {
            reloj.adelantar(Duration.ofMinutes(40));
            hora = reloj.instant().atZone(reglas.zonaHoraria()).toLocalTime();
        }
        return hora.truncatedTo(ChronoUnit.MINUTES);
    }

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    /** Los días indicados con la misma entrada; salida 8 horas después. */
    private static Response programar(String sesion, LocalDate desde, Integer tolerancia, LocalTime entrada,
                                      DayOfWeek... dias) {
        List<Map<String, Object>> lista = new ArrayList<>();
        for (DayOfWeek dia : dias) {
            lista.add(Map.of("day", dia.name(), "start", entrada.toString(), "end", entrada.plusHours(8).toString()));
        }
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("from", desde == null ? null : desde.toString());
        cuerpo.put("toleranceMinutes", tolerancia);
        cuerpo.put("days", lista);
        return panel(sesion).body(cuerpo).post(HORARIO);
    }

    private static Response atrasos(String sesion) {
        return panel(sesion).get("/api/admin/lateness");
    }

    private static int idDe(String admin, String codigo) {
        return panel(admin).get("/api/admin/employees").then().extract().path("find { it.code == '" + codigo + "' }.id");
    }

    @Test
    void sinHorarioNoHayAtrasosNiSeInventaUno() {
        String admin = empresaEnEscritorio("hr-sin");
        DeskPunchTest.Empleado ana = empleado("hr-sin", admin, "A1");
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);

        panel(admin).get(HORARIO).then().statusCode(200)
                .body("current", nullValue()).body("upcoming", hasSize(0)).body("today", is(hoy().toString()));
        atrasos(admin).then().statusCode(200)
                .body("configured", is(false)).body("workingDay", is(false))
                .body("employees", hasSize(1)).body("employees[0].minutesLate", nullValue());
    }

    @Test
    void laToleranciaEsDeGraciaYElAtrasoSeCuentaDesdeQueTermina() {
        String admin = empresaEnEscritorio("hr-atraso");
        DeskPunchTest.Empleado ana = empleado("hr-atraso", admin, "A1");
        LocalTime ahora = ahora();
        // Entrada hace 10 minutos con 5 de tolerancia: marca ahora → 5 minutos de atraso (no 10)
        programar(admin, hoy(), 5, ahora.minusMinutes(10), DayOfWeek.values()).then().statusCode(200)
                .body("toleranceMinutes", is(5)).body("days", hasSize(7));
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);

        atrasos(admin).then().statusCode(200)
                .body("configured", is(true)).body("workingDay", is(true))
                .body("start", startsWith(ahora.minusMinutes(10).toString()))   // «HH:mm» o «HH:mm:ss»
                .body("toleranceMinutes", is(5))
                .body("employees[0].minutesLate", is(5)).body("employees[0].exempt", is(false));

        // Con tolerancia 0 (estricto), desde hoy: reemplaza la de hoy y se recalcula todo el día
        programar(admin, hoy(), 0, ahora.minusMinutes(10), DayOfWeek.values()).then().statusCode(200);
        atrasos(admin).then().body("employees[0].minutesLate", is(10));
        // Dentro de la tolerancia: a tiempo
        programar(admin, hoy(), 15, ahora.minusMinutes(10), DayOfWeek.values()).then().statusCode(200);
        atrasos(admin).then().body("employees[0].minutesLate", is(0));
    }

    @Test
    void unDiaQueNoSeTrabajaNoGeneraAtrasoPeroLasMarcasSeVen() {
        String admin = empresaEnEscritorio("hr-libre");
        DeskPunchTest.Empleado ana = empleado("hr-libre", admin, "A1");
        DayOfWeek otroDia = hoy().getDayOfWeek().plus(1);
        programar(admin, hoy(), 5, LocalTime.of(8, 0), otroDia).then().statusCode(200);
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);

        atrasos(admin).then().body("configured", is(true)).body("workingDay", is(false))
                .body("start", nullValue()).body("employees[0].minutesLate", nullValue());
        panel(admin).get("/api/admin/daily-report").then().body("$", hasSize(1));
    }

    @Test
    void sinControlDeHorarioNuncaTieneAtraso() {
        String admin = empresaEnEscritorio("hr-confianza");
        DeskPunchTest.Empleado ana = empleado("hr-confianza", admin, "A1");
        int id = idDe(admin, "A1");
        programar(admin, hoy(), 0, ahora().minusMinutes(30), DayOfWeek.values()).then().statusCode(200);

        panel(admin).body(Map.of("controlled", false)).post("/api/admin/employees/" + id + "/attendance-control")
                .then().statusCode(204);
        panel(admin).get("/api/admin/employees").then().body("find { it.code == 'A1' }.attendanceControlled", is(false));
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);

        atrasos(admin).then().body("employees[0].minutesLate", nullValue()).body("employees[0].exempt", is(true));
        panel(admin).get("/api/admin/audit").then()
                .body("find { it.action == 'EMPLOYEE_ATTENDANCE_CONTROL_CHANGED' }.changes.attendanceControl.after",
                        is(false));
        panel(admin).body(Map.of()).post("/api/admin/employees/" + id + "/attendance-control").then().statusCode(400);
    }

    @Test
    void elPasadoNoSeCambiaYLoProgramadoSeCorrigeOSeCancela() {
        String admin = empresaEnEscritorio("hr-versiones");
        programar(admin, hoy().minusDays(1), 5, LocalTime.of(8, 0), DayOfWeek.MONDAY).then().statusCode(400)
                .body("motivo", is("HORARIO_FECHA_PASADA"));
        int actual = programar(admin, hoy(), 5, LocalTime.of(8, 0), DayOfWeek.MONDAY).then().statusCode(200)
                .extract().path("id");
        int futuro = programar(admin, hoy().plusDays(10), 5, LocalTime.of(7, 30), DayOfWeek.MONDAY)
                .then().statusCode(200).extract().path("id");
        // Corregir el programado: misma fecha, reemplaza
        programar(admin, hoy().plusDays(10), 10, LocalTime.of(7, 30), DayOfWeek.MONDAY).then().statusCode(200);

        panel(admin).get(HORARIO).then()
                .body("current.id", is(actual)).body("current.from", is(hoy().toString()))
                .body("upcoming", hasSize(1)).body("upcoming[0].toleranceMinutes", is(10));

        panel(admin).delete(HORARIO + "/" + actual).then().statusCode(409).body("motivo", is("HORARIO_YA_EMPEZO"));
        panel(admin).delete(HORARIO + "/" + futuro).then().statusCode(204);
        panel(admin).delete(HORARIO + "/" + futuro).then().statusCode(404);
        panel(admin).get(HORARIO).then().body("upcoming", hasSize(0));

        // Bitácora: programó (hoy), programó y corrigió (futuro), canceló; lo más reciente primero
        panel(admin).get("/api/admin/audit?action=SCHEDULE_CANCELLED").then().body("$", hasSize(1));
        panel(admin).get("/api/admin/audit?action=SCHEDULE_SAVED").then()
                .body("$", hasSize(3))
                .body("[2].changes.monday.before", nullValue())
                .body("[2].changes.monday.after", is("08:00–16:00"))
                .body("[0].changes.toleranceMinutes.before", is(5))
                .body("[0].changes.toleranceMinutes.after", is(10));
    }

    @Test
    void horariosNoValidosSeRechazan() {
        String admin = empresaEnEscritorio("hr-invalido");
        programar(admin, hoy(), 5, LocalTime.of(8, 0)).then().statusCode(400).body("motivo", is("HORARIO_NO_VALIDO"));
        programar(admin, hoy(), 121, LocalTime.of(8, 0), DayOfWeek.MONDAY).then().statusCode(400);
        programar(admin, hoy(), null, LocalTime.of(8, 0), DayOfWeek.MONDAY).then().statusCode(400);
        programar(admin, null, 5, LocalTime.of(8, 0), DayOfWeek.MONDAY).then().statusCode(400);
        programar(admin, hoy(), 5, LocalTime.of(8, 0), DayOfWeek.MONDAY, DayOfWeek.MONDAY).then().statusCode(400);
        Map<String, Object> igual = Map.of("from", hoy().toString(), "toleranceMinutes", 5,
                "days", List.of(Map.of("day", "MONDAY", "start", "08:00", "end", "08:00")));
        panel(admin).body(igual).post(HORARIO).then().statusCode(400);
        panel(admin).get("/api/admin/audit?action=SCHEDULE_SAVED").then().body("$", hasSize(0));
    }

    @Test
    void soloLaAdminCambiaElHorarioYLecturaVeLosAtrasos() {
        String admin = empresaEnEscritorio("hr-roles");
        empleado("hr-roles", admin, "A1");
        String enlace = panel(admin).body(Map.of("name", "Lectura", "email", "lectura@hr-roles.test", "role", "READER"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        String lectura = login("lectura@hr-roles.test", CONTRASENA).getCookie("admin_session");

        panel(lectura).get(HORARIO).then().statusCode(403);
        programar(lectura, hoy(), 5, LocalTime.of(8, 0), DayOfWeek.MONDAY).then().statusCode(403);
        panel(lectura).body(Map.of("controlled", false))
                .post("/api/admin/employees/" + idDe(admin, "A1") + "/attendance-control").then().statusCode(403);
        atrasos(lectura).then().statusCode(200);
    }

    private static final String RESUMEN = "/api/admin/attendance-summary";

    @Test
    void quienNoMarcoApareceDesdeSuIngresoYLasNovedadesSuman() {
        String admin = empresaEnEscritorio("hr-faltan");
        DeskPunchTest.Empleado ana = empleado("hr-faltan", admin, "A1");
        empleado("hr-faltan", admin, "B1");   // nunca marcó: igual debe marcar desde su ingreso (hoy)
        LocalDate ayer = hoy();
        programar(admin, ayer, 5, ahora().minusMinutes(30), DayOfWeek.values()).then().statusCode(200);
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);   // 25 minutos tarde, sin salida
        // B1 ya pasó su entrada y su gracia, pero su jornada no terminó: todavía no es ausencia
        atrasos(admin).then().statusCode(200)
                .body("missing", hasSize(1)).body("missing[0].code", is("B1")).body("missing[0].absent", is(false));

        // Al día siguiente, a la misma hora: ninguno marcó todavía (los dos pendientes)
        reloj.adelantar(Duration.ofDays(1));
        String sesion = login("admin@hr-faltan.test", CONTRASENA).getCookie("admin_session");
        atrasos(sesion).then().statusCode(200)
                .body("missing.code", is(List.of("A1", "B1"))).body("employees", hasSize(0));

        // Días laborables = asistió + justificados + ausencias + pendiente
        panel(sesion).queryParam("from", ayer.toString()).queryParam("to", hoy().toString()).get(RESUMEN)
                .then().statusCode(200)
                .body("configured", is(true))
                .body("employees", hasSize(2))
                .body("employees.find { it.code == 'A1' }.workingDays", is(2))
                .body("employees.find { it.code == 'A1' }.attendedDays", is(1))
                .body("employees.find { it.code == 'A1' }.absentDays", is(0))
                .body("employees.find { it.code == 'A1' }.pendingDays", is(1))
                .body("employees.find { it.code == 'A1' }.lateCount", is(1))
                .body("employees.find { it.code == 'A1' }.lateMinutes", is(25))
                .body("employees.find { it.code == 'A1' }.incompleteWorkdays", is(1))
                .body("employees.find { it.code == 'A1' }.workedMinutes", is(0))
                .body("employees.find { it.code == 'B1' }.workingDays", is(2))
                .body("employees.find { it.code == 'B1' }.absentDays", is(1))   // ayer: ausencia
                .body("employees.find { it.code == 'B1' }.pendingDays", is(1));
    }

    @Test
    void elResumenRechazaPeriodosNoValidosYPorDefectoEsElMesActual() {
        String admin = empresaEnEscritorio("hr-periodo");
        panel(admin).queryParam("from", hoy().toString()).queryParam("to", hoy().minusDays(1).toString()).get(RESUMEN)
                .then().statusCode(400).body("motivo", is("PERIODO_NO_VALIDO"));
        panel(admin).queryParam("from", hoy().minusDays(62).toString()).queryParam("to", hoy().toString()).get(RESUMEN)
                .then().statusCode(400);
        panel(admin).get(RESUMEN).then().statusCode(200)
                .body("from", is(hoy().withDayOfMonth(1).toString())).body("to", is(hoy().toString()))
                .body("configured", is(false));
    }
}
