package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import javax.sql.DataSource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Sesiones en el servidor. Cada prueba usa su propio empleado de demo (0901..0910, db/test)
 * para no depender del orden de ejecución.
 */
@QuarkusTest
class SessionTest {

    private static final String LLAVE_DEMO = "demo-llave-tablet-cambiar-en-produccion";

    @Inject
    TestClock reloj;

    @Inject
    DataSource dataSource;

    @Test
    void unSegundoIngresoReemplazaAlPrimero() {
        String primera = sesion("0901");
        String segunda = sesion("0901");

        pedirToken(primera, "192.0.2.1").then().statusCode(401).body("motivo", is("SESION_REEMPLAZADA"));
        pedirToken(segunda, "192.0.2.1").then().statusCode(200);
    }

    @Test
    void unQrDeUnaSesionAnteriorSeRechaza() {
        String ip = "192.0.2.2";
        latido(ip);
        String primera = sesion("0902");
        String token = pedirToken(primera, ip).then().statusCode(200).extract().path("token");

        sesion("0902");

        validar(token, ip).then().statusCode(422).body("motivo", is("TOKEN_DE_SESION_CERRADA"));
    }

    @Test
    void unIngresoFallidoNoCierraLaSesionVigente() {
        String vigente = sesion("0903");

        login("0903", "0000", "192.0.2.3").then().statusCode(401);

        pedirToken(vigente, "192.0.2.3").then().statusCode(200);
    }

    @Test
    void ingresosSimultaneosDejanUnaSolaSesionActiva() throws Exception {
        List<CompletableFuture<Integer>> ingresos = IntStream.range(0, 10)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> login("0904", "1234", "192.0.2.4").statusCode()))
                .toList();
        for (CompletableFuture<Integer> ingreso : ingresos) {
            assertEquals(200, ingreso.get());
        }

        assertEquals(1, contar("""
                SELECT count(*) FROM employee_session s JOIN empleado e ON e.id = s.employee_id
                WHERE e.codigo = '0904' AND s.revoked_at IS NULL"""));
    }

    @Test
    void conActividadAntesDeQuinceDiasLaSesionSigue() {
        String sesion = sesion("0905");
        reloj.adelantar(Duration.ofDays(14));

        pedirToken(sesion, "192.0.2.5").then().statusCode(200);
    }

    @Test
    void aLosQuinceDiasSinActividadLaSesionVenceYNoSeRenueva() {
        String sesion = sesion("0906");
        reloj.adelantar(Duration.ofDays(15));

        pedirToken(sesion, "192.0.2.6").then().statusCode(401).body("motivo", is("SESION_VENCIDA"));
        pedirToken(sesion, "192.0.2.6").then().statusCode(401).body("motivo", is("SESION_VENCIDA"));
    }

    @Test
    void salirRevocaLaSesionEnElServidor() {
        String sesion = sesion("0907");

        given().cookie("sesion", sesion).post("/api/salir").then().statusCode(204);

        pedirToken(sesion, "192.0.2.7").then().statusCode(401).body("motivo", is("SESION_REVOCADA"));
    }

    @Test
    void laRevocacionPorScriptCortaElAcceso() throws SQLException {
        String sesion = sesion("0908");

        ejecutar("""
                UPDATE employee_session SET revoked_at = now(), revoke_reason = 'ADMIN'
                WHERE revoked_at IS NULL
                  AND employee_id = (SELECT id FROM empleado WHERE codigo = '0908')""");

        pedirToken(sesion, "192.0.2.8").then().statusCode(401).body("motivo", is("SESION_REVOCADA"));
    }

    @Test
    void elLimiteDeIntentosBloqueaSoloEsaCuenta() {
        String ip = "192.0.2.9";
        for (int i = 0; i < 5; i++) {
            login("0909", "0000", ip).then().statusCode(401);
        }

        login("0909", "1234", ip).then().statusCode(429).body("motivo", is("DEMASIADOS_INTENTOS"));
        login("0910", "1234", ip).then().statusCode(200);
    }

    // ---------- Ayudas ----------

    private static Response login(String codigo, String pin, String ip) {
        return given().contentType(ContentType.JSON).header("X-Forwarded-For", ip)
                .body(Map.of("empresa", "demo", "codigo", codigo, "pin", pin))
                .post("/api/login");
    }

    private static String sesion(String codigo) {
        Response respuesta = login(codigo, "1234", "192.0.2.100");
        respuesta.then().statusCode(200);
        PrivacyTestSupport.aceptarAviso(respuesta.getCookie("sesion"));
        return respuesta.getCookie("sesion");
    }

    private static Response pedirToken(String sesion, String ip) {
        return given().cookie("sesion", sesion).header("X-Forwarded-For", ip).post("/api/qr/token");
    }

    private static void latido(String ip) {
        given().header("X-Llave-Equipo", LLAVE_DEMO).header("X-Forwarded-For", ip)
                .post("/api/latido").then().statusCode(204);
    }

    private static Response validar(String token, String ip) {
        return given().header("X-Llave-Equipo", LLAVE_DEMO).header("X-Forwarded-For", ip)
                .contentType(ContentType.JSON).body(Map.of("token", token))
                .post("/api/validar");
    }

    private long contar(String sql) throws SQLException {
        try (Connection conexion = dataSource.getConnection(); Statement sentencia = conexion.createStatement();
             ResultSet resultado = sentencia.executeQuery(sql)) {
            resultado.next();
            return resultado.getLong(1);
        }
    }

    private void ejecutar(String sql) throws SQLException {
        try (Connection conexion = dataSource.getConnection(); Statement sentencia = conexion.createStatement()) {
            sentencia.executeUpdate(sql);
        }
    }
}
