package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.IntStream;

import static com.asistencia.AdminTestSupport.CONTRASENA;
import static com.asistencia.AdminTestSupport.LLAVE_OPERADOR;
import static com.asistencia.AdminTestSupport.activar;
import static com.asistencia.AdminTestSupport.crear;
import static com.asistencia.AdminTestSupport.login;
import static com.asistencia.AdminTestSupport.sesionNueva;
import static com.asistencia.AdminTestSupport.tokenDe;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

/** Panel de la administradora: activación con enlace, ingreso, sesión y reporte. Cada prueba usa su propio correo. */
@QuarkusTest
class AdministratorTest {

    @Inject
    TestClock reloj;

    @Test
    void activaIngresaYVeSuPerfilYElReporte() {
        String sesion = sesionNueva("demo", "flujo@demo.test");

        given().cookie("admin_session", sesion).get("/api/admin/me")
                .then().statusCode(200).body("email", is("flujo@demo.test")).body("role", is("ADMIN"))
                .body("company.code", is("demo"));
        given().cookie("admin_session", sesion).get("/api/admin/daily-report").then().statusCode(200);

        given().cookie("admin_session", sesion).post("/api/admin/logout").then().statusCode(204);
        given().cookie("admin_session", sesion).get("/api/admin/me")
                .then().statusCode(401).body("motivo", is("SESION_REVOCADA"));
    }

    @Test
    void elReporteExigeSesionDelPanel() {
        given().get("/api/admin/daily-report").then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
        given().cookie("admin_session", "inventada").get("/api/admin/daily-report")
                .then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
    }

    @Test
    void elEnlaceSoloSirveUnaVez() {
        String token = tokenDe(crear("demo", "una-vez@demo.test").then().statusCode(201)
                .extract().path("activationLink"));

        activar(token, CONTRASENA).then().statusCode(204);
        activar(token, "otra-clave-distinta").then().statusCode(400).body("motivo", is("ENLACE_NO_VALIDO"));
    }

    @Test
    void unEnlaceVencidoNoSirve() {
        String token = tokenDe(crear("demo", "vencido@demo.test").then().statusCode(201)
                .extract().path("activationLink"));
        reloj.adelantar(Duration.ofHours(48));

        activar(token, CONTRASENA).then().statusCode(400).body("motivo", is("ENLACE_NO_VALIDO"));
    }

    @Test
    void unaContrasenaCortaNoGastaElEnlace() {
        String token = tokenDe(crear("demo", "corta@demo.test").then().statusCode(201)
                .extract().path("activationLink"));

        activar(token, "corta").then().statusCode(400).body("motivo", is("CONTRASENA_NO_VALIDA"));
        activar(token, CONTRASENA).then().statusCode(204);
    }

    @Test
    void credencialesErroneasDanElMismoError() {
        sesionNueva("demo", "errores@demo.test");
        crear("demo", "sin-activar@demo.test").then().statusCode(201);

        login("errores@demo.test", "clave-equivocada").then().statusCode(401).body("motivo", is("ACCESO_INVALIDO"));
        login("nadie@demo.test", CONTRASENA).then().statusCode(401).body("motivo", is("ACCESO_INVALIDO"));
        login("sin-activar@demo.test", CONTRASENA).then().statusCode(401).body("motivo", is("ACCESO_INVALIDO"));
        login("  ERRORES@demo.test ", CONTRASENA).then().statusCode(200);   // el correo se normaliza
    }

    @Test
    void elCorreoEsUnicoSinImportarMayusculas() {
        crear("demo", "unico@demo.test").then().statusCode(201);
        crear("beta", "Unico@Demo.test").then().statusCode(409).body("motivo", is("CORREO_YA_REGISTRADO"));
    }

    @Test
    void laSesionVenceTrasOchoHorasSinUso() {
        String sesion = sesionNueva("demo", "inactiva@demo.test");
        reloj.adelantar(Duration.ofHours(8));

        given().cookie("admin_session", sesion).get("/api/admin/me")
                .then().statusCode(401).body("motivo", is("SESION_VENCIDA"));
    }

    @Test
    void restablecerLaContrasenaCierraLasSesionesAbiertas() {
        int id = crear("demo", "restablecer@demo.test").then().statusCode(201).extract().path("id");
        sesionNueva("demo", "otra-restablecer@demo.test");   // otra cuenta no se ve afectada
        String activacion = given().header("X-Operator-Key", LLAVE_OPERADOR)
                .post("/api/operator/administrators/" + id + "/access-link").then().statusCode(201).extract().path("link");
        activar(tokenDe(activacion), CONTRASENA).then().statusCode(204);
        String sesion = login("restablecer@demo.test", CONTRASENA).getCookie("admin_session");

        String restablecer = given().header("X-Operator-Key", LLAVE_OPERADOR)
                .post("/api/operator/administrators/" + id + "/access-link").then().statusCode(201).extract().path("link");
        activar(tokenDe(restablecer), "clave-nueva-segura").then().statusCode(204);

        given().cookie("admin_session", sesion).get("/api/admin/me")
                .then().statusCode(401).body("motivo", is("SESION_REVOCADA"));
        login("restablecer@demo.test", CONTRASENA).then().statusCode(401);
        login("restablecer@demo.test", "clave-nueva-segura").then().statusCode(200);
    }

    @Test
    void desactivarCortaElAccesoAlInstante() {
        int id = crear("demo", "desactivar@demo.test").then().statusCode(201).extract().path("id");
        String sesion = sesionDe(id, "desactivar@demo.test");

        given().header("X-Operator-Key", LLAVE_OPERADOR).post("/api/operator/administrators/" + id + "/deactivate")
                .then().statusCode(204);

        given().cookie("admin_session", sesion).get("/api/admin/me").then().statusCode(401);
        login("desactivar@demo.test", CONTRASENA).then().statusCode(401).body("motivo", is("ACCESO_INVALIDO"));
    }

    @Test
    void elLimiteDeIntentosBloqueaLaCuenta() {
        sesionNueva("demo", "intentos@demo.test");
        IntStream.range(0, 5).forEach(i -> login("intentos@demo.test", "clave-equivocada").then().statusCode(401));

        login("intentos@demo.test", CONTRASENA).then().statusCode(429).body("motivo", is("DEMASIADOS_INTENTOS"));
    }

    @Test
    void usarUnEnlaceNuevoDesbloqueaLaCuenta() {
        String correo = "desbloqueo@demo.test";
        int id = crear("demo", correo).then().statusCode(201).extract().path("id");
        // IP propia: los fallos de esta prueba no cuentan para el límite por IP de las demás
        IntStream.range(0, 5).forEach(i -> loginDesde("192.0.2.201", correo, "clave-equivocada").then().statusCode(401));
        loginDesde("192.0.2.201", correo, CONTRASENA).then().statusCode(429).body("motivo", is("DEMASIADOS_INTENTOS"));

        String enlace = given().header("X-Operator-Key", LLAVE_OPERADOR)
                .post("/api/operator/administrators/" + id + "/access-link").then().statusCode(201).extract().path("link");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);

        loginDesde("192.0.2.201", correo, CONTRASENA).then().statusCode(200);
    }

    // ---------- Ayudas ----------

    private static io.restassured.response.Response loginDesde(String ip, String correo, String contrasena) {
        return given().contentType(io.restassured.http.ContentType.JSON).header("X-Forwarded-For", ip)
                .body(java.util.Map.of("email", correo, "password", contrasena))
                .post("/api/admin/login");
    }

    private static String sesionDe(int id, String correo) {
        String enlace = given().header("X-Operator-Key", LLAVE_OPERADOR)
                .post("/api/operator/administrators/" + id + "/access-link").then().statusCode(201).extract().path("link");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        return login(correo, CONTRASENA).getCookie("admin_session");
    }
}
