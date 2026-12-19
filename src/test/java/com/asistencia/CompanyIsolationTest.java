package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Map;
import javax.sql.DataSource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Aislamiento entre empresas. Usa "demo" (db/demo) y "beta" (db/test), que repiten el código 0142.
 * Las IPs se simulan con X-Forwarded-For.
 */
@QuarkusTest
class CompanyIsolationTest {

    private static final String LLAVE_DEMO = "demo-llave-tablet-cambiar-en-produccion";
    private static final String LLAVE_BETA = "beta-llave-tablet-pruebas";

    @Inject
    DataSource dataSource;

    @Inject
    TestClock reloj;

    @Test
    void elMismoCodigoEnDosEmpresasSonEmpleadosDistintos() {
        login("demo", "0142").then().statusCode(200).body("nombre", is("María Fernanda López"));
        login("beta", "0142").then().statusCode(200).body("nombre", is("Bruno Beta"));
    }

    @Test
    void unaEmpresaInexistenteNoPermiteIngresar() {
        login("no-existe", "0142").then().statusCode(401).body("motivo", is("CREDENCIALES_INVALIDAS"));
    }

    @Test
    void unTokenDeOtraEmpresaSeRechaza() {
        String ip = "198.51.100.10";
        String sesion = sesion("beta", "0142");
        latido(LLAVE_BETA, ip);
        String token = token(sesion, ip);

        validar(LLAVE_DEMO, token, ip).then().statusCode(422).body("motivo", is("TOKEN_NO_EXISTE"));
    }

    @Test
    void unTokenSeValidaConUnaTabletDeSuEmpresa() {
        String ip = "198.51.100.20";
        String sesion = sesion("beta", "0142");
        latido(LLAVE_BETA, ip);
        String token = token(sesion, ip);

        validar(LLAVE_BETA, token, ip).then().statusCode(200).body("nombre", is("Bruno Beta"));
    }

    @Test
    void elLatidoDeOtraEmpresaNoEsReferenciaDeRed() {
        String ip = "203.0.113.77";
        latido(LLAVE_BETA, ip);
        String sesion = sesion("demo", "0107");

        given().cookie("sesion", sesion).header("X-Forwarded-For", ip)
                .post("/api/qr/token")
                .then().statusCode(200).body("estadoRed", not(is("EN_RED")));
    }

    @Test
    void elReporteMuestraSoloLaEmpresaDeLaAdministradora() {
        reloj.adelantar(Duration.ofMinutes(2));   // respeta el intervalo mínimo si otra prueba ya marcó a Bruno Beta
        String ipBeta = "198.51.100.30";
        latido(LLAVE_BETA, ipBeta);
        validar(LLAVE_BETA, token(sesion("beta", "0142"), ipBeta), ipBeta).then().statusCode(200);
        String ipDemo = "198.51.100.31";
        latido(LLAVE_DEMO, ipDemo);
        validar(LLAVE_DEMO, token(sesion("demo", "0914"), ipDemo), ipDemo).then().statusCode(200);
        reloj.adelantar(Duration.ofMinutes(2));   // y deja libre a Bruno Beta para las demás pruebas

        String panelBeta = AdminTestSupport.sesionNueva("beta", "aislamiento@beta.test");
        given().cookie("admin_session", panelBeta).get("/api/admin/daily-report")
                .then().statusCode(200)
                .body("nombre", hasItem("Bruno Beta"))
                .body("nombre", not(hasItem("Prueba 14")));
    }

    @Test
    void laBaseRechazaUnaMarcacionEntreEmpresas() {
        // Empleado y empresa de demo, tablet de beta
        String sql = """
                INSERT INTO marcacion (company_id, empleado_id, equipo_id, tipo, fecha_hora, ip)
                VALUES ((SELECT id FROM company WHERE code = 'demo'),
                        (SELECT e.id FROM empleado e JOIN company c ON c.id = e.company_id
                          WHERE c.code = 'demo' AND e.codigo = '0142'),
                        (SELECT q.id FROM equipo q JOIN company c ON c.id = q.company_id WHERE c.code = 'beta'),
                        'ENTRADA', now(), '192.0.2.1')
                """;
        assertThrows(SQLException.class, () -> ejecutar(sql));
    }

    @Test
    void laBaseRechazaUnCodigoRepetidoEnLaMismaEmpresa() {
        String sql = """
                INSERT INTO empleado (company_id, codigo, nombre, pin_hash, activo)
                SELECT id, '0142', 'Duplicado', 'x', true FROM company WHERE code = 'demo'
                """;
        assertThrows(SQLException.class, () -> ejecutar(sql));
    }

    // ---------- Ayudas ----------

    private static io.restassured.response.Response login(String empresa, String codigo) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("empresa", empresa, "codigo", codigo, "pin", "1234"))
                .post("/api/login");
    }

    private static String sesion(String empresa, String codigo) {
        io.restassured.response.Response respuesta = login(empresa, codigo);
        respuesta.then().statusCode(200);
        PrivacyTestSupport.aceptarAviso(respuesta.getCookie("sesion"));
        return respuesta.getCookie("sesion");
    }

    private static void latido(String llave, String ip) {
        given().header("X-Llave-Equipo", llave).header("X-Forwarded-For", ip)
                .post("/api/latido")
                .then().statusCode(204);
    }

    private static String token(String sesion, String ip) {
        return given().cookie("sesion", sesion).header("X-Forwarded-For", ip)
                .post("/api/qr/token")
                .then().statusCode(200).body("estadoRed", is("EN_RED"))
                .extract().path("token");
    }

    private static io.restassured.response.Response validar(String llave, String token, String ip) {
        return given().header("X-Llave-Equipo", llave).header("X-Forwarded-For", ip)
                .contentType(ContentType.JSON)
                .body(Map.of("token", token))
                .post("/api/validar");
    }

    private void ejecutar(String sql) throws SQLException {
        try (Connection conexion = dataSource.getConnection(); Statement sentencia = conexion.createStatement()) {
            sentencia.executeUpdate(sql);
        }
    }
}
