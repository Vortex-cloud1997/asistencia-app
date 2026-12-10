package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

/** Seguro por defecto: sin huella configurada, ninguna llave abre /api/operator. */
@QuarkusTest
@TestProfile(OperatorNotConfiguredTest.WithoutKeyHash.class)
class OperatorNotConfiguredTest {

    public static class WithoutKeyHash implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("asistencia.operator.key-hash", "");
        }
    }

    @Test
    void evenTheTestKeyDoesNotOpenTheDoor() {
        given().header("X-Operator-Key", "operador-llave-pruebas").get("/api/operator/companies/demo/devices")
                .then().statusCode(401).body("motivo", is("OPERADOR_NO_AUTORIZADO"));
    }
}
