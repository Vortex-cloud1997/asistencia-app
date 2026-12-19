package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import javax.sql.DataSource;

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
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Reglas de marcación por empresa: solo la ADMIN las cambia, cada cambio queda en la bitácora (que todos los roles
 * ven y nadie edita) y se aplican al marcar. Sin guardarlas, la empresa usa las del despliegue.
 */
@QuarkusTest
class CompanyRulesTest {

    private static final String REGLAS = "/api/admin/company/rules";
    /** Solo las filas de reglas: el alta de la empresa y de sus administradoras también quedan en la bitácora. */
    private static final String HISTORIAL_REGLAS = "/api/admin/audit?action=COMPANY_RULES_UPDATED";

    @Inject
    TestClock reloj;

    @Inject
    DataSource dataSource;

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    private static Response guardar(String sesion, int intervaloS, int horas, String fueraDeZona, boolean validarRed,
                                    Integer version) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("minIntervalSeconds", intervaloS);
        cuerpo.put("maxWorkdayHours", horas);
        cuerpo.put("outOfZone", fueraDeZona);
        cuerpo.put("validateNetwork", validarRed);
        cuerpo.put("version", version);
        return panel(sesion).body(cuerpo).put(REGLAS);
    }

    /** Crea una administradora con ese rol y devuelve su sesión. */
    private static String conRol(String admin, String empresa, String rol) {
        String correo = rol.toLowerCase() + "@" + empresa + ".test";
        String enlace = panel(admin).body(Map.of("name", "Rol " + rol, "email", correo, "role", rol))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        return login(correo, CONTRASENA).getCookie("admin_session");
    }

    @Test
    void sinGuardarlasLaEmpresaUsaLasDelDespliegue() {
        String admin = empresaEnEscritorio("rg-defecto");
        panel(admin).get(REGLAS).then().statusCode(200)
                .body("minIntervalSeconds", is(60)).body("maxWorkdayHours", is(16))
                .body("outOfZone", is("REGISTRAR")).body("validateNetwork", is(true))
                .body("version", is(0)).body("byDefault", is(true));
        panel(admin).get(HISTORIAL_REGLAS).then().statusCode(200).body("$", hasSize(0));
    }

    @Test
    void cadaCambioQuedaEnLaBitacoraConAntesYDespues() {
        String admin = empresaEnEscritorio("rg-cambio");

        guardar(admin, 120, 16, "RECHAZAR", true, 0).then().statusCode(200)
                .body("minIntervalSeconds", is(120)).body("outOfZone", is("RECHAZAR"))
                .body("version", is(1)).body("byDefault", is(false));

        panel(admin).get(HISTORIAL_REGLAS).then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].action", is("COMPANY_RULES_UPDATED"))
                .body("[0].entity", is("COMPANY"))
                .body("[0].actorType", is("ADMIN"))
                .body("[0].actorName", is("Administradora de prueba"))
                .body("[0].changes.minIntervalSeconds.before", is(60))
                .body("[0].changes.minIntervalSeconds.after", is(120))
                .body("[0].changes.outOfZone.before", is("REGISTRAR"))
                .body("[0].changes.outOfZone.after", is("RECHAZAR"))
                .body("[0].changes", not(hasKey("maxWorkdayHours")))   // solo lo que cambió
                .body("[0].changes", not(hasKey("validateNetwork")));

        // Sin cambios: no sube la versión ni se agrega otra línea
        guardar(admin, 120, 16, "RECHAZAR", true, 1).then().statusCode(200).body("version", is(1));
        panel(admin).get(HISTORIAL_REGLAS).then().body("$", hasSize(1));

        guardar(admin, 120, 12, "RECHAZAR", false, 1).then().statusCode(200).body("version", is(2));
        panel(admin).get(HISTORIAL_REGLAS).then().body("$", hasSize(2))
                .body("[0].changes.maxWorkdayHours.after", is(12))   // lo más reciente primero
                .body("[0].changes.validateNetwork.after", is(false));
    }

    @Test
    void conUnaVersionViejaNoSePisaElCambioDeOtra() {
        String admin = empresaEnEscritorio("rg-version");
        guardar(admin, 90, 16, "REGISTRAR", true, 0).then().statusCode(200);
        guardar(admin, 30, 16, "REGISTRAR", true, 0).then().statusCode(409).body("motivo", is("REGLAS_CAMBIARON"));
        panel(admin).get(REGLAS).then().body("minIntervalSeconds", is(90));
    }

    @Test
    void fueraDeRangoOIncompletasSeRechazan() {
        String admin = empresaEnEscritorio("rg-rango");
        guardar(admin, 5, 16, "REGISTRAR", true, 0).then().statusCode(400).body("motivo", is("REGLAS_NO_VALIDAS"));
        guardar(admin, 1801, 16, "REGISTRAR", true, 0).then().statusCode(400);
        guardar(admin, 60, 1, "REGISTRAR", true, 0).then().statusCode(400);
        guardar(admin, 60, 25, "REGISTRAR", true, 0).then().statusCode(400);
        panel(admin).body(Map.of("minIntervalSeconds", 60, "version", 0)).put(REGLAS).then().statusCode(400);
        panel(admin).get(HISTORIAL_REGLAS).then().body("$", hasSize(0));
    }

    @Test
    void soloLaAdminLasCambiaYTodosVenElHistorial() {
        String admin = empresaEnEscritorio("rg-roles");
        guardar(admin, 90, 16, "REGISTRAR", true, 0).then().statusCode(200);

        for (String rol : new String[] {"READER", "SUPPORT"}) {
            String sesion = conRol(admin, "rg-roles", rol);
            guardar(sesion, 30, 16, "REGISTRAR", true, 1).then().statusCode(403);
            panel(sesion).get(REGLAS).then().statusCode(403);
            panel(sesion).get(HISTORIAL_REGLAS).then().statusCode(200).body("$", hasSize(1));
        }
    }

    @Test
    void unaEmpresaNoVeElHistorialNiLasReglasDeOtra() {
        String propia = empresaEnEscritorio("rg-propia");
        guardar(propia, 90, 16, "RECHAZAR", true, 0).then().statusCode(200);

        String ajena = empresaEnEscritorio("rg-ajena");
        panel(ajena).get(HISTORIAL_REGLAS).then().statusCode(200).body("$", hasSize(0));
        panel(ajena).get(REGLAS).then().body("minIntervalSeconds", is(60)).body("outOfZone", is("REGISTRAR"));
    }

    @Test
    void lasReglasDeLaEmpresaSeAplicanAlMarcar() {
        String admin = empresaEnEscritorio("rg-marcar");
        DeskPunchTest.Empleado ana = empleado("rg-marcar", admin, "A1");
        guardar(admin, 120, 16, "RECHAZAR", true, 0).then().statusCode(200);

        marcar(ana, qrDeLaPc(ana), LAT + 0.01, LNG).then().statusCode(403).body("motivo", is("FUERA_DE_ZONA"));
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("ENTRADA"));
        reloj.adelantar(Duration.ofSeconds(61));
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(409).body("motivo", is("MARCACION_MUY_SEGUIDA"));
        reloj.adelantar(Duration.ofSeconds(60));
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("SALIDA"));

        // Otra empresa sigue con las del despliegue: lejos se registra como «fuera de zona»
        String otra = empresaEnEscritorio("rg-marcar-otra");
        DeskPunchTest.Empleado beto = empleado("rg-marcar-otra", otra, "B1");
        marcar(beto, qrDeLaPc(beto), LAT + 0.01, LNG).then().statusCode(200).body("fueraDeZona", is(true));
    }

    @Test
    void sinValidarLaRedElCelularDeLaTabletSiempreRecibeSuQr() {
        String admin = empresaEnEscritorio("rg-red");
        String temporal = panel(admin).body(Map.of("code", "T1", "name", "Tablet", "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(201).extract().path("temporaryPin");
        String sesion = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", "rg-red", "codigo", "T1", "pin", temporal)).post("/api/login").getCookie("sesion");
        given().cookie("sesion", sesion).contentType(ContentType.JSON).body(Map.of("pin", "7395")).post("/api/pin")
                .then().statusCode(204);
        sesion = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", "rg-red", "codigo", "T1", "pin", "7395")).post("/api/login").getCookie("sesion");
        PrivacyTestSupport.aceptarAviso(sesion);

        // Valida la red y no hay tablets con latido: no se sabe si está en la red
        given().cookie("sesion", sesion).header("X-Forwarded-For", "192.0.2.90").post("/api/qr/token")
                .then().statusCode(200).body("estadoRed", not(is("EN_RED")));
        guardar(admin, 60, 16, "REGISTRAR", false, 0).then().statusCode(200);
        given().cookie("sesion", sesion).header("X-Forwarded-For", "192.0.2.90").post("/api/qr/token")
                .then().statusCode(200).body("estadoRed", is("EN_RED"));
    }

    @Test
    void laBitacoraNoSeEditaNiSeBorra() throws SQLException {
        String admin = empresaEnEscritorio("rg-inmutable");
        guardar(admin, 90, 16, "REGISTRAR", true, 0).then().statusCode(200);

        try (Connection conexion = dataSource.getConnection(); Statement sql = conexion.createStatement()) {
            assertThrows(SQLException.class, () -> sql.executeUpdate("UPDATE audit_log SET actor_name = 'Otra'"));
            assertThrows(SQLException.class, () -> sql.executeUpdate("DELETE FROM audit_log"));
            assertThrows(SQLException.class, () -> sql.executeUpdate("TRUNCATE audit_log"));
        }
        panel(admin).get(HISTORIAL_REGLAS).then().body("$", hasSize(1))
                .body("[0].actorName", is("Administradora de prueba"));
    }
}
