package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static com.asistencia.AdminTestSupport.CONTRASENA;
import static com.asistencia.AdminTestSupport.LLAVE_OPERADOR;
import static com.asistencia.AdminTestSupport.activar;
import static com.asistencia.AdminTestSupport.login;
import static com.asistencia.AdminTestSupport.sesionNueva;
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
 * Sedes: cada empleado y cada tablet tienen la suya; marcar en otra no se rechaza, queda «otra sede».
 * La sede «Oficina este» queda a ~2,2 km de la principal (radio 150 m). Cada prueba usa su propia empresa.
 */
@QuarkusTest
class SitesTest {

    private static final double LAT_ESTE = LAT + 0.02;

    @Inject
    TestClock reloj;

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    private static int crearSede(String admin, String nombre, Double lat, Double lng, Integer radio) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("name", nombre);
        cuerpo.put("latitude", lat);
        cuerpo.put("longitude", lng);
        cuerpo.put("radiusM", radio);
        return panel(admin).body(cuerpo).post("/api/admin/sites").then().statusCode(201).extract().path("id");
    }

    private static int idDe(String admin, String codigo) {
        return panel(admin).get("/api/admin/employees").then().extract()
                .path("find { it.code == '" + codigo + "' }.id");
    }

    @Test
    void laEmpresaNaceConSuSedePrincipalYElModoEscritorioUsaSuUbicacion() {
        String admin = empresaEnEscritorio("sd-principal");
        panel(admin).get("/api/admin/sites").then().statusCode(200).body("$", hasSize(1))
                .body("[0].name", is("Oficina principal")).body("[0].main", is(true))
                .body("[0].latitude", is((float) LAT)).body("[0].radiusM", is(150));
    }

    @Test
    void marcarEnOtraSedeSeRegistraYAlCambiarDeSedeYaEsLaSuya() {
        String admin = empresaEnEscritorio("sd-otra");
        int este = crearSede(admin, "Oficina este", LAT_ESTE, LNG, 150);
        DeskPunchTest.Empleado ana = empleado("sd-otra", admin, "A1");

        marcar(ana, qrDeLaPc(ana), LAT_ESTE, LNG).then().statusCode(200)
                .body("fueraDeZona", is(false)).body("otraSede", is(true)).body("sede", is("Oficina este"));
        panel(admin).get("/api/admin/daily-report").then()
                .body("find { it.nombre == 'Empleado A1' }.sede", is("Oficina este"))
                .body("find { it.nombre == 'Empleado A1' }.otraSede", is(true));

        panel(admin).body(Map.of("siteId", este)).post("/api/admin/employees/" + idDe(admin, "A1") + "/site")
                .then().statusCode(204);
        reloj.adelantar(Duration.ofSeconds(61));
        marcar(ana, qrDeLaPc(ana), LAT_ESTE, LNG).then().statusCode(200)
                .body("otraSede", is(false)).body("sede", is("Oficina este"));
    }

    @Test
    void elAltaPuedeElegirLaSedeYNoUnaDesactivada() {
        String admin = empresaEnEscritorio("sd-alta");
        int este = crearSede(admin, "Oficina este", null, null, null);
        int vieja = crearSede(admin, "Vieja", null, null, null);
        panel(admin).post("/api/admin/sites/" + vieja + "/deactivate").then().statusCode(204);

        panel(admin).body(Map.of("code", "E1", "name", "En el este", "siteId", este, "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(201);
        panel(admin).get("/api/admin/employees").then().body("find { it.code == 'E1' }.siteId", is(este))
                .body("find { it.code == 'E1' }.punchMode", is("TABLET"));
        panel(admin).body(Map.of("code", "E2", "name", "En la vieja", "siteId", vieja, "punchMode", "TABLET"))
                .post("/api/admin/employees").then().statusCode(409).body("motivo", is("SEDE_INACTIVA"));
        // Desde su PC (la forma por defecto de esta empresa) necesita una sede con ubicación
        panel(admin).body(Map.of("code", "E4", "name", "PC en el este", "siteId", este)).post("/api/admin/employees")
                .then().statusCode(409).body("motivo", is("SEDE_SIN_UBICACION"));
        // Sin sede: la principal
        panel(admin).body(Map.of("code", "E3", "name", "Sin elegir")).post("/api/admin/employees").then().statusCode(201);
        int principal = panel(admin).get("/api/admin/sites").then().extract().path("find { it.main }.id");
        panel(admin).get("/api/admin/employees").then().body("find { it.code == 'E3' }.siteId", is(principal));
    }

    @Test
    void lejosDeTodasLasSedesSigueSiendoFueraDeZona() {
        String admin = empresaEnEscritorio("sd-lejos");
        crearSede(admin, "Oficina este", LAT_ESTE, LNG, 150);
        DeskPunchTest.Empleado ana = empleado("sd-lejos", admin, "A1");
        marcar(ana, qrDeLaPc(ana), LAT + 0.05, LNG).then().statusCode(200)
                .body("fueraDeZona", is(true)).body("sede", nullValue()).body("otraSede", is(false));
    }

    @Test
    void reglasAlAdministrarSedes() {
        String admin = empresaEnEscritorio("sd-reglas");
        int este = crearSede(admin, "Oficina este", null, null, null);   // sin ubicación: solo tablets
        int principal = panel(admin).get("/api/admin/sites").then().extract().path("find { it.main }.id");
        // Con tablet: puede estar en una sede sin ubicación
        panel(admin).body(Map.of("code", "A1", "name", "Empleado A1", "punchMode", "TABLET")).post("/api/admin/employees")
                .then().statusCode(201);

        panel(admin).body(Map.of("name", "oficina ESTE")).post("/api/admin/sites")
                .then().statusCode(409).body("motivo", is("SEDE_YA_EXISTE"));
        panel(admin).body(Map.of("name", "Media", "latitude", LAT)).post("/api/admin/sites")
                .then().statusCode(400);
        panel(admin).post("/api/admin/sites/" + principal + "/deactivate")
                .then().statusCode(409).body("motivo", is("SEDE_PRINCIPAL"));
        // En el modo escritorio la principal no puede quedar sin ubicación
        panel(admin).body(Map.of("name", "Oficina principal")).put("/api/admin/sites/" + principal)
                .then().statusCode(409).body("motivo", is("SEDE_PRINCIPAL_SIN_UBICACION"));

        int empleadoId = idDe(admin, "A1");
        panel(admin).body(Map.of("siteId", este)).post("/api/admin/employees/" + empleadoId + "/site").then().statusCode(204);
        panel(admin).post("/api/admin/sites/" + este + "/deactivate")
                .then().statusCode(409).body("motivo", is("SEDE_CON_EMPLEADOS"));
        panel(admin).body(Map.of("siteId", principal)).post("/api/admin/employees/" + empleadoId + "/site").then().statusCode(204);
        panel(admin).post("/api/admin/sites/" + este + "/deactivate").then().statusCode(204);
        panel(admin).body(Map.of("siteId", este)).post("/api/admin/employees/" + empleadoId + "/site")
                .then().statusCode(409).body("motivo", is("SEDE_INACTIVA"));
    }

    @Test
    void lecturaVeLasSedesPeroNoLasCambiaYOtraEmpresaNoLasVe() {
        String admin = empresaEnEscritorio("sd-roles");
        int este = crearSede(admin, "Oficina este", null, null, null);
        String enlace = panel(admin).body(Map.of("name", "Lectura", "email", "lectura@sd-roles.test", "role", "READER"))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        String lectura = login("lectura@sd-roles.test", CONTRASENA).getCookie("admin_session");

        panel(lectura).get("/api/admin/sites").then().statusCode(200).body("$", hasSize(2));
        panel(lectura).body(Map.of("name", "Otra")).post("/api/admin/sites").then().statusCode(403);

        String ajena = empresaEnEscritorio("sd-ajena");
        panel(ajena).body(Map.of("name", "Robada")).put("/api/admin/sites/" + este)
                .then().statusCode(404).body("motivo", is("SEDE_NO_ENCONTRADA"));
    }

    @Test
    void laTabletDeOtraSedeRegistraOtraSede() {
        String empresa = "sd-tablet";
        operador().body(Map.of("code", empresa, "name", "Empresa " + empresa)).post("/api/operator/companies")
                .then().statusCode(201);
        String admin = sesionNueva(empresa, "admin@" + empresa + ".test");
        int este = crearSede(admin, "Oficina este", null, null, null);
        String llave = operador().body(Map.of("name", "Tablet este", "siteId", este))
                .post("/api/operator/companies/" + empresa + "/devices").then().statusCode(201).extract().path("key");

        String temporal = panel(admin).body(Map.of("code", "T1", "name", "Empleado T1")).post("/api/admin/employees")
                .then().statusCode(201).extract().path("temporaryPin");
        String sesion = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", empresa, "codigo", "T1", "pin", temporal)).post("/api/login")
                .then().statusCode(200).extract().cookie("sesion");
        given().cookie("sesion", sesion).contentType(ContentType.JSON).body(Map.of("pin", "7395")).post("/api/pin")
                .then().statusCode(204);
        PrivacyTestSupport.aceptarAviso(sesion);
        String token = given().cookie("sesion", sesion).header("X-Forwarded-For", "192.0.2.77").post("/api/qr/token")
                .then().statusCode(200).extract().path("token");
        given().header("X-Llave-Equipo", llave).header("X-Forwarded-For", "192.0.2.77").contentType(ContentType.JSON)
                .body(Map.of("token", token)).post("/api/validar").then().statusCode(200);

        panel(admin).get("/api/admin/daily-report").then()
                .body("find { it.nombre == 'Empleado T1' }.sede", is("Oficina este"))
                .body("find { it.nombre == 'Empleado T1' }.otraSede", is(true));
    }

    private static RequestSpecification operador() {
        return given().header("X-Operator-Key", LLAVE_OPERADOR).contentType(ContentType.JSON);
    }
}
