package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.asistencia.AdminTestSupport.CONTRASENA;
import static com.asistencia.AdminTestSupport.LLAVE_OPERADOR;
import static com.asistencia.AdminTestSupport.activar;
import static com.asistencia.AdminTestSupport.login;
import static com.asistencia.AdminTestSupport.sesionNueva;
import static com.asistencia.AdminTestSupport.tokenDe;
import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/**
 * Modo escritorio: cada empleado marca solo desde su celular registrado (cookie {@code dispositivo}).
 * El primer ingreso lo registra; soporte lo libera. Cada prueba usa su propia empresa.
 */
@QuarkusTest
class RegisteredPhoneTest {

    private record Escenario(String empresa, String admin, int empleadoId, String pin) {
    }

    private static RequestSpecification operador() {
        return given().header("X-Operator-Key", LLAVE_OPERADOR).contentType(ContentType.JSON);
    }

    /** Empresa (en modo escritorio si se pide) con una ADMIN y un empleado con PIN temporal. */
    private static Escenario escenario(String empresa, boolean escritorio) {
        operador().body(Map.of("code", empresa, "name", "Empresa " + empresa)).post("/api/operator/companies")
                .then().statusCode(201);
        if (escritorio) {
            operador().body(Map.of("latitude", -2.17, "longitude", -79.92, "radiusM", 150))
                    .put("/api/operator/companies/" + empresa + "/desk-settings").then().statusCode(200);
        }
        String admin = sesionNueva(empresa, "admin@" + empresa + ".test");
        Response creado = given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("code", "C1", "name", "Carla Celular")).post("/api/admin/employees");
        creado.then().statusCode(201);
        return new Escenario(empresa, admin, creado.path("id"), creado.path("temporaryPin"));
    }

    private static Response loginCelular(Escenario e, String dispositivo) {
        RequestSpecification peticion = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", e.empresa(), "codigo", "C1", "pin", e.pin()));
        if (dispositivo != null) {
            peticion = peticion.cookie("dispositivo", dispositivo);
        }
        return peticion.post("/api/login");
    }

    private static String sesionConRol(Escenario e, String rol) {
        String correo = rol.toLowerCase() + "@" + e.empresa() + ".test";
        String enlace = given().cookie("admin_session", e.admin()).contentType(ContentType.JSON)
                .body(Map.of("name", "Persona " + rol, "email", correo, "role", rol))
                .post("/api/admin/administrators").then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        return login(correo, CONTRASENA).getCookie("admin_session");
    }

    @Test
    void elPrimerIngresoRegistraElCelularYSoloEseSirve() {
        Escenario e = escenario("cel-registro", true);
        Response primero = loginCelular(e, null);
        primero.then().statusCode(200);
        String dispositivo = primero.getCookie("dispositivo");
        assertThat(dispositivo, notNullValue());

        // El mismo celular vuelve a entrar sin problema (y no recibe otro secreto)
        Response otraVez = loginCelular(e, dispositivo);
        otraVez.then().statusCode(200);
        assertThat(otraVez.getCookie("dispositivo"), nullValue());

        // Otro celular (sin cookie o con una inventada) no entra, aunque el PIN sea correcto
        loginCelular(e, null).then().statusCode(403).body("motivo", is("DISPOSITIVO_NO_REGISTRADO"));
        loginCelular(e, "otro-celular").then().statusCode(403).body("motivo", is("DISPOSITIVO_NO_REGISTRADO"));

        given().cookie("admin_session", e.admin()).get("/api/admin/mobile-devices")
                .then().statusCode(200).body("$", hasSize(1)).body("employeeId", hasItem(e.empleadoId()));
    }

    @Test
    void unCelularRechazadoNoCierraLaSesionDelRegistrado() {
        Escenario e = escenario("cel-intruso", true);
        Response primero = loginCelular(e, null);
        String sesion = primero.getCookie("sesion");

        loginCelular(e, null).then().statusCode(403);
        given().cookie("sesion", sesion).get("/api/yo").then().statusCode(200);
    }

    @Test
    void soporteLiberaElCelularYElSiguienteQuedaRegistrado() {
        Escenario e = escenario("cel-liberar", true);
        Response viejo = loginCelular(e, null);
        String dispositivoViejo = viejo.getCookie("dispositivo");
        String sesionVieja = viejo.getCookie("sesion");
        String soporte = sesionConRol(e, "SUPPORT");

        given().cookie("admin_session", soporte).delete("/api/admin/mobile-devices/" + e.empleadoId())
                .then().statusCode(204);

        // El celular anterior pierde su sesión y ya no entra; el nuevo queda registrado
        given().cookie("sesion", sesionVieja).get("/api/yo").then().statusCode(401);
        String dispositivoNuevo = loginCelular(e, null).then().statusCode(200).extract().cookie("dispositivo");
        assertThat(dispositivoNuevo, notNullValue());
        loginCelular(e, dispositivoViejo).then().statusCode(403).body("motivo", is("DISPOSITIVO_NO_REGISTRADO"));
        loginCelular(e, dispositivoNuevo).then().statusCode(200);

        // Liberar de nuevo es idempotente
        given().cookie("admin_session", soporte).delete("/api/admin/mobile-devices/" + e.empleadoId())
                .then().statusCode(204);
        given().cookie("admin_session", soporte).get("/api/admin/mobile-devices").then().statusCode(200).body("$", empty());
    }

    @Test
    void lecturaVeLosCelularesPeroNoPuedeLiberar() {
        Escenario e = escenario("cel-lectura", true);
        loginCelular(e, null).then().statusCode(200);
        String lectura = sesionConRol(e, "READER");

        given().cookie("admin_session", lectura).get("/api/admin/mobile-devices").then().statusCode(200).body("$", hasSize(1));
        given().cookie("admin_session", lectura).delete("/api/admin/mobile-devices/" + e.empleadoId())
                .then().statusCode(403);
        given().cookie("admin_session", lectura).get("/api/admin/me")
                .then().body("permissions", not(hasItem("DEVICE_RELEASE")));
    }

    @Test
    void noSeLiberaElCelularDeUnEmpleadoDeOtraEmpresa() {
        Escenario mia = escenario("cel-mia", true);
        Escenario otra = escenario("cel-otra", true);
        loginCelular(otra, null).then().statusCode(200);

        given().cookie("admin_session", mia.admin()).delete("/api/admin/mobile-devices/" + otra.empleadoId())
                .then().statusCode(404).body("motivo", is("EMPLEADO_NO_ENCONTRADO"));
        given().cookie("admin_session", otra.admin()).get("/api/admin/mobile-devices").then().body("$", hasSize(1));
    }

    @Test
    void enModoTabletElCelularNoSeRegistra() {
        Escenario e = escenario("cel-tablet", false);
        Response primero = loginCelular(e, null);
        primero.then().statusCode(200);
        assertThat(primero.getCookie("dispositivo"), nullValue());
        loginCelular(e, null).then().statusCode(200);
        given().cookie("admin_session", e.admin()).get("/api/admin/mobile-devices").then().statusCode(200).body("$", empty());
    }

    @Test
    void laPcNoRegistraNiExigeElCelular() {
        Escenario e = escenario("cel-pc", true);
        loginCelular(e, null).then().statusCode(200);
        Response pc = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", e.empresa(), "codigo", "C1", "pin", e.pin())).post("/api/escritorio/login");
        pc.then().statusCode(200);
        assertThat(pc.getCookie("dispositivo"), nullValue());
    }
}
