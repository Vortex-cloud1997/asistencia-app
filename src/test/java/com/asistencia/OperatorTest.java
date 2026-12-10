package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;

/** Altas del operador. La llave de pruebas es pública; su huella está en %test de application.properties. */
@QuarkusTest
class OperatorTest {

    private static final String OPERATOR_KEY = "operador-llave-pruebas";

    @Test
    void rejectsMissingOrWrongKey() {
        given().get("/api/operator/companies/demo/devices")
                .then().statusCode(401).body("motivo", is("OPERADOR_NO_AUTORIZADO"));
        given().header("X-Operator-Key", "otra-llave").get("/api/operator/companies/demo/devices")
                .then().statusCode(401).body("motivo", is("OPERADOR_NO_AUTORIZADO"));
    }

    @Test
    void createsCompanyAndRejectsDuplicateCode() {
        Map<String, String> company = Map.of("code", "op-create", "name", "Empresa Operador", "primaryColor", "#0043BD");

        operator().contentType(ContentType.JSON).body(company).post("/api/operator/companies")
                .then().statusCode(201).body("code", is("op-create"));
        operator().contentType(ContentType.JSON).body(company).post("/api/operator/companies")
                .then().statusCode(409).body("motivo", is("EMPRESA_YA_EXISTE"));
        given().get("/api/empresas/op-create").then().statusCode(200).body("name", is("Empresa Operador"));
    }

    @Test
    void rejectsInvalidCompanyCode() {
        operator().contentType(ContentType.JSON).body(Map.of("code", "Con Espacios", "name", "X"))
                .post("/api/operator/companies")
                .then().statusCode(400).body("motivo", is("DATOS_NO_VALIDOS"));
    }

    @Test
    void newDeviceKeyWorksUntilDeactivated() {
        operator().contentType(ContentType.JSON).body(Map.of("code", "op-device", "name", "Empresa Tablet"))
                .post("/api/operator/companies").then().statusCode(201);

        var registered = operator().contentType(ContentType.JSON).body(Map.of("name", "Tablet entrada"))
                .post("/api/operator/companies/op-device/devices")
                .then().statusCode(201).body("key", matchesPattern("\\S{40,}")).extract();
        String key = registered.path("key");
        int id = registered.path("id");

        heartbeat(key).then().statusCode(204);
        operator().get("/api/operator/companies/op-device/devices")
                .then().statusCode(200).body("active", hasItem(true)).body("[0].key", nullValue());   // la llave nunca vuelve

        operator().post("/api/operator/devices/" + id + "/deactivate").then().statusCode(204);

        heartbeat(key).then().statusCode(401).body("motivo", is("EQUIPO_NO_AUTORIZADO"));
        operator().get("/api/operator/companies/op-device/devices").then().body("active", hasItem(false));
    }

    @Test
    void returns404ForUnknownCompanyOrDevice() {
        operator().contentType(ContentType.JSON).body(Map.of("name", "Tablet"))
                .post("/api/operator/companies/no-existe/devices")
                .then().statusCode(404).body("motivo", is("EMPRESA_NO_ENCONTRADA"));
        operator().post("/api/operator/devices/999999/deactivate")
                .then().statusCode(404).body("motivo", is("EQUIPO_NO_ENCONTRADO"));
    }

    // ---------- Helpers ----------

    private static RequestSpecification operator() {
        return given().header("X-Operator-Key", OPERATOR_KEY);
    }

    private static Response heartbeat(String deviceKey) {
        return given().header("X-Llave-Equipo", deviceKey).header("X-Forwarded-For", "192.0.2.80").post("/api/latido");
    }
}
