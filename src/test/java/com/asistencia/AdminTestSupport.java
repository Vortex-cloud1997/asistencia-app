package com.asistencia;

import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.util.Map;

import static io.restassured.RestAssured.given;

/** Ayudas para crear, activar e ingresar con administradoras en las pruebas. */
final class AdminTestSupport {

    static final String LLAVE_OPERADOR = "operador-llave-pruebas";
    static final String CONTRASENA = "una-clave-segura";

    private AdminTestSupport() {
    }

    /** Crea la administradora con el operador y devuelve la respuesta (id y enlace de activación). */
    static Response crear(String empresa, String correo) {
        return given().header("X-Operator-Key", LLAVE_OPERADOR).contentType(ContentType.JSON)
                .body(Map.of("name", "Administradora de prueba", "email", correo))
                .post("/api/operator/companies/" + empresa + "/administrators");
    }

    /** El token es lo que va después de «#» en el enlace. */
    static String tokenDe(String enlace) {
        return enlace.substring(enlace.indexOf('#') + 1);
    }

    static Response activar(String token, String contrasena) {
        return given().contentType(ContentType.JSON).body(Map.of("token", token, "password", contrasena))
                .post("/api/admin/activate");
    }

    static Response login(String correo, String contrasena) {
        return given().contentType(ContentType.JSON).header("X-Forwarded-For", "192.0.2.200")
                .body(Map.of("email", correo, "password", contrasena))
                .post("/api/admin/login");
    }

    /** Crea, activa e ingresa. Devuelve el valor de la cookie admin_session. */
    static String sesionNueva(String empresa, String correo) {
        String enlace = crear(empresa, correo).then().statusCode(201).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        Response respuesta = login(correo, CONTRASENA);
        respuesta.then().statusCode(200);
        return respuesta.getCookie("admin_session");
    }
}
