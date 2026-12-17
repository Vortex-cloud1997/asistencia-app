package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

/** La tablet muestra en su encabezado de qué empresa y sede es; solo con una llave válida. */
@QuarkusTest
class DeviceIdentityTest {

    private static final String LLAVE_DEMO = "demo-llave-tablet-cambiar-en-produccion";

    @Test
    void conLlaveValidaDevuelveLaEmpresaYLaSedeDeLaTablet() {
        given().header("X-Llave-Equipo", LLAVE_DEMO).get("/api/equipo")
                .then().statusCode(200)
                .body("empresa", is("Empresa demo"))
                .body("sede", is("Oficina principal"));
    }

    @Test
    void sinLlaveOConUnaLlaveAjenaNoRevelaNada() {
        given().get("/api/equipo")
                .then().statusCode(401).body("motivo", is("EQUIPO_NO_AUTORIZADO"));
        given().header("X-Llave-Equipo", "llave-que-no-existe").get("/api/equipo")
                .then().statusCode(401).body("motivo", is("EQUIPO_NO_AUTORIZADO"));
    }
}
