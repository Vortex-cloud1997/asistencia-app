package com.asistencia;

import com.asistencia.core.application.AttendanceRules;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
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
import static org.hamcrest.Matchers.nullValue;

/**
 * Teletrabajo por fechas: lo registra la ADMIN (sin motivo). Esos días, quien marca desde su PC puede estar lejos de
 * las sedes sin quedar «fuera de zona», y quien marca con tablet marca desde la app, sin QR (foto y ubicación).
 * Oficina de prueba en (-2.17, -79.92) con radio de 150 m; «casa» a ~1,1 km.
 */
@QuarkusTest
class TeletrabajoTest {

    private static final String PIN = "7395";
    private static final String FOTO = "/9j/4AAQSkZJRgABAQAAAQABAAD/2Q==";
    private static final double CASA_LAT = LAT + 0.01;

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

    private static Response periodo(String admin, int empleadoId, LocalDate desde, LocalDate hasta) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("employeeId", empleadoId);
        cuerpo.put("from", desde == null ? null : desde.toString());
        cuerpo.put("to", hasta == null ? null : hasta.toString());
        return panel(admin).body(cuerpo).post("/api/admin/remote-work");
    }

    /** Alta de alguien que marca con tablet, con su PIN propio; devuelve la cookie de la sesión de su celular. */
    private static String conTablet(String empresa, String admin, String codigo) {
        String temporal = panel(admin).body(Map.of("code", codigo, "name", "Empleado " + codigo, "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(201).extract().path("temporaryPin");
        String sesion = loginCelular(empresa, codigo, temporal);
        given().cookie("sesion", sesion).contentType(ContentType.JSON).body(Map.of("pin", PIN)).post("/api/pin")
                .then().statusCode(204);
        return loginCelular(empresa, codigo, PIN);
    }

    private static String loginCelular(String empresa, String codigo, String pin) {
        Response r = given().contentType(ContentType.JSON).body(Map.of("empresa", empresa, "codigo", codigo, "pin", pin))
                .post("/api/login");
        r.then().statusCode(200);
        PrivacyTestSupport.aceptarAviso(r.getCookie("sesion"));
        return r.getCookie("sesion");
    }

    private static Response desdeCasa(String sesion, Double lat, Double lng) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("latitud", lat);
        cuerpo.put("longitud", lng);
        cuerpo.put("precisionM", lat == null ? null : 20);
        cuerpo.put("foto", FOTO);
        return given().cookie("sesion", sesion).contentType(ContentType.JSON).body(cuerpo).post("/api/teletrabajo/marcar");
    }

    @Test
    void laAdminRegistraYQuitaPeriodosConFechasValidasYSinCruces() {
        String admin = empresaEnEscritorio("tt-periodos");
        empleado("tt-periodos", admin, "A1");
        int id = idDe(admin, "A1");
        LocalDate hoy = hoy();

        int periodoId = periodo(admin, id, hoy, hoy.plusDays(4)).then().statusCode(201)
                .body("from", is(hoy.toString())).body("to", is(hoy.plusDays(4).toString()))
                .extract().path("id");
        periodo(admin, id, hoy.plusDays(4), hoy.plusDays(6)).then().statusCode(409).body("motivo", is("TELETRABAJO_SE_CRUZA"));
        periodo(admin, id, hoy.plusDays(5), hoy.plusDays(6)).then().statusCode(201);   // pegado, sin cruzarse

        periodo(admin, id, hoy.plusDays(9), hoy.plusDays(8)).then().statusCode(400)
                .body("motivo", is("TELETRABAJO_FECHAS_NO_VALIDAS"));
        periodo(admin, id, hoy.minusDays(5), hoy.minusDays(1)).then().statusCode(400)
                .body("motivo", is("TELETRABAJO_FECHAS_NO_VALIDAS"));
        periodo(admin, id, hoy.plusDays(10), hoy.plusDays(400)).then().statusCode(400)
                .body("motivo", is("TELETRABAJO_FECHAS_NO_VALIDAS"));
        periodo(admin, id, null, hoy).then().statusCode(400);
        periodo(admin, 999_999, hoy, hoy).then().statusCode(404);

        panel(admin).get("/api/admin/remote-work?employeeId=" + id).then().statusCode(200).body("$", hasSize(2));
        panel(admin).get("/api/admin/employees").then()
                .body("find { it.code == 'A1' }.remoteWorkUntil", is(hoy.plusDays(4).toString()));

        panel(admin).delete("/api/admin/remote-work/" + periodoId).then().statusCode(204);
        panel(admin).delete("/api/admin/remote-work/" + periodoId).then().statusCode(404);
        panel(admin).get("/api/admin/employees").then().body("find { it.code == 'A1' }.remoteWorkUntil", nullValue());
    }

    @Test
    void otraEmpresaNoVeNiQuitaLosPeriodos() {
        String admin = empresaEnEscritorio("tt-propia");
        empleado("tt-propia", admin, "A1");
        int id = idDe(admin, "A1");
        int periodoId = periodo(admin, id, hoy(), hoy()).then().statusCode(201).extract().path("id");

        String ajena = empresaEnEscritorio("tt-ajena");
        panel(ajena).get("/api/admin/remote-work?employeeId=" + id).then().statusCode(404);
        periodo(ajena, id, hoy(), hoy()).then().statusCode(404);
        panel(ajena).delete("/api/admin/remote-work/" + periodoId).then().statusCode(404);
    }

    @Test
    void soloLaAdminLoRegistra() {
        String admin = empresaEnEscritorio("tt-roles");
        empleado("tt-roles", admin, "A1");
        int id = idDe(admin, "A1");
        int periodoId = periodo(admin, id, hoy(), hoy()).then().statusCode(201).extract().path("id");

        for (String rol : new String[] {"READER", "SUPPORT"}) {
            String correo = rol.toLowerCase() + "@tt-roles.test";
            String enlace = panel(admin).body(Map.of("name", rol, "email", correo, "role", rol))
                    .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
            activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
            String sesion = login(correo, CONTRASENA).getCookie("admin_session");

            panel(sesion).get("/api/admin/remote-work?employeeId=" + id).then().statusCode(200);   // verlo sí
            periodo(sesion, id, hoy().plusDays(3), hoy().plusDays(3)).then().statusCode(403);
            panel(sesion).delete("/api/admin/remote-work/" + periodoId).then().statusCode(403);
        }
    }

    @Test
    void desdeSuPcEnTeletrabajoLejosDeLasSedesNoEsFueraDeZona() {
        String admin = empresaEnEscritorio("tt-pc");
        DeskPunchTest.Empleado ana = empleado("tt-pc", admin, "A1");
        DeskPunchTest.Empleado beto = empleado("tt-pc", admin, "B1");
        periodo(admin, idDe(admin, "A1"), hoy(), hoy()).then().statusCode(201);

        marcar(ana, qrDeLaPc(ana), CASA_LAT, LNG).then().statusCode(200)
                .body("fueraDeZona", is(false)).body("teletrabajo", is(true));
        marcar(beto, qrDeLaPc(beto), CASA_LAT, LNG).then().statusCode(200)
                .body("fueraDeZona", is(true)).body("teletrabajo", is(false));

        // En su sede, aunque tenga teletrabajo, cuenta como su sede
        reloj.adelantar(Duration.ofSeconds(61));
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("teletrabajo", is(false));

        panel(admin).get("/api/admin/daily-report").then().statusCode(200)
                .body("findAll { it.nombre == 'Empleado A1' }.teletrabajo", is(java.util.List.of(true, false)))
                .body("find { it.nombre == 'Empleado B1' }.teletrabajo", is(false));
    }

    @Test
    void conTabletMarcaDesdeLaAppSoloEnSusDiasDeTeletrabajo() {
        String admin = empresaEnEscritorio("tt-tablet");
        String carla = conTablet("tt-tablet", admin, "T1");
        int id = idDe(admin, "T1");

        given().cookie("sesion", carla).get("/api/yo").then().body("modo", is("TABLET")).body("teletrabajoHoy", is(false));
        desdeCasa(carla, CASA_LAT, LNG).then().statusCode(403).body("motivo", is("SIN_TELETRABAJO_HOY"));

        periodo(admin, id, hoy(), hoy().plusDays(1)).then().statusCode(201);
        given().cookie("sesion", carla).get("/api/yo").then().body("teletrabajoHoy", is(true));

        desdeCasa(carla, CASA_LAT, LNG).then().statusCode(200)
                .body("tipo", is("ENTRADA")).body("teletrabajo", is(true)).body("sinUbicacion", is(false));
        desdeCasa(carla, CASA_LAT, LNG).then().statusCode(409).body("motivo", is("MARCACION_MUY_SEGUIDA"));
        reloj.adelantar(Duration.ofSeconds(61));
        desdeCasa(carla, null, null).then().statusCode(200)   // sin ubicación se registra igual
                .body("tipo", is("SALIDA")).body("sinUbicacion", is(true));

        panel(admin).get("/api/admin/daily-report").then().statusCode(200)
                .body("findAll { it.nombre == 'Empleado T1' }.origen", is(java.util.List.of("REMOTE", "REMOTE")))
                .body("findAll { it.nombre == 'Empleado T1' }.conFoto", is(java.util.List.of(true, true)))
                .body("findAll { it.nombre == 'Empleado T1' }.ubicacion.fueraDeZona",
                        is(java.util.List.of(false, true)));
    }

    @Test
    void desdeCasaNoEsParaQuienMarcaDesdeSuPcNiSinSesion() {
        String admin = empresaEnEscritorio("tt-no");
        DeskPunchTest.Empleado ana = empleado("tt-no", admin, "A1");
        periodo(admin, idDe(admin, "A1"), hoy(), hoy()).then().statusCode(201);

        desdeCasa(ana.celular(), CASA_LAT, LNG).then().statusCode(403).body("motivo", is("MARCA_DESDE_SU_PC"));
        given().contentType(ContentType.JSON).body(Map.of()).post("/api/teletrabajo/marcar").then().statusCode(401);
    }
}
