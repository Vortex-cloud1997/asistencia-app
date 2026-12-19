package com.asistencia;

import io.restassured.http.ContentType;

import java.util.Map;

import static io.restassured.RestAssured.given;

/** Para las pruebas que marcan: desde el aviso de privacidad, nadie marca sin tocar «Entendido». */
final class PrivacyTestSupport {

    private PrivacyTestSupport() {
    }

    /** Lee el aviso vigente con la sesión del celular y lo acepta. Queda guardado por empleado: basta una vez. */
    static void aceptarAviso(String sesionCelular) {
        String version = given().cookie("sesion", sesionCelular).get("/api/privacidad")
                .then().statusCode(200).extract().path("version");
        given().cookie("sesion", sesionCelular).contentType(ContentType.JSON).body(Map.of("version", version))
                .post("/api/privacidad/aceptar").then().statusCode(200);
    }
}
