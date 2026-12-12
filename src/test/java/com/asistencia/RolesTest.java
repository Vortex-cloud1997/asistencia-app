package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.asistencia.AdminTestSupport.CONTRASENA;
import static com.asistencia.AdminTestSupport.activar;
import static com.asistencia.AdminTestSupport.login;
import static com.asistencia.AdminTestSupport.sesionNueva;
import static com.asistencia.AdminTestSupport.tokenDe;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Roles del panel: READER solo mira, SUPPORT además restablece PIN, ADMIN hace todo y gestiona a las demás.
 * Cada prueba usa sus propios correos y empleados.
 */
@QuarkusTest
class RolesTest {

    /** La ADMIN crea a otra administradora con el rol indicado; esta se activa e ingresa. Devuelve su cookie. */
    private static String sesionConRol(String sesionAdmin, String correo, String rol) {
        String enlace = crearAdministradora(sesionAdmin, correo, rol).then().statusCode(201)
                .body("activationLink", notNullValue()).extract().path("activationLink");
        activar(tokenDe(enlace), CONTRASENA).then().statusCode(204);
        var respuesta = login(correo, CONTRASENA);
        respuesta.then().statusCode(200).body("role", is(rol));
        return respuesta.getCookie("admin_session");
    }

    private static io.restassured.response.Response crearAdministradora(String sesion, String correo, String rol) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON)
                .body(Map.of("name", "Persona " + rol, "email", correo, "role", rol))
                .post("/api/admin/administrators");
    }

    /** La ADMIN da de alta un empleado propio para la prueba y devuelve su id. */
    private static int empleadoNuevo(String sesionAdmin, String codigo) {
        return given().cookie("admin_session", sesionAdmin).contentType(ContentType.JSON)
                .body(Map.of("code", codigo, "name", "Empleado " + codigo))
                .post("/api/admin/employees")
                .then().statusCode(201).extract().path("id");
    }

    private static int idDe(String sesionAdmin, String correo) {
        return given().cookie("admin_session", sesionAdmin).get("/api/admin/administrators")
                .then().statusCode(200).extract().path("find { it.email == '" + correo + "' }.id");
    }

    @Test
    void lecturaVeElReporteYLasFotosPeroNoCambiaNada() {
        String admin = sesionNueva("demo", "roles-admin-1@demo.test");
        String lectura = sesionConRol(admin, "roles-lectura-1@demo.test", "READER");
        int empleado = empleadoNuevo(admin, "R-01");

        given().cookie("admin_session", lectura).get("/api/admin/me")
                .then().statusCode(200).body("permissions", hasItems("REPORT_READ", "PHOTO_READ", "EMPLOYEE_READ"))
                .body("permissions", not(hasItem("PIN_RESET")));
        given().cookie("admin_session", lectura).get("/api/admin/daily-report").then().statusCode(200);
        given().cookie("admin_session", lectura).get("/api/admin/employees").then().statusCode(200);
        // 404 y no 403: el permiso pasó, la foto no existe
        given().cookie("admin_session", lectura).get("/api/admin/punches/999999/photo").then().statusCode(404);

        given().cookie("admin_session", lectura).post("/api/admin/employees/" + empleado + "/reset-pin")
                .then().statusCode(403).body("motivo", is("SIN_PERMISO"));
        given().cookie("admin_session", lectura).post("/api/admin/employees/" + empleado + "/deactivate")
                .then().statusCode(403).body("motivo", is("SIN_PERMISO"));
        given().cookie("admin_session", lectura).get("/api/admin/administrators")
                .then().statusCode(403).body("motivo", is("SIN_PERMISO"));
    }

    @Test
    void soporteRestableceElPinPeroNoDaDeAltaEmpleados() {
        String admin = sesionNueva("demo", "roles-admin-2@demo.test");
        String soporte = sesionConRol(admin, "roles-soporte-2@demo.test", "SUPPORT");
        int empleado = empleadoNuevo(admin, "R-02");

        given().cookie("admin_session", soporte).post("/api/admin/employees/" + empleado + "/reset-pin")
                .then().statusCode(200).body("temporaryPin", notNullValue());
        given().cookie("admin_session", soporte).contentType(ContentType.JSON)
                .body(Map.of("code", "R-02B", "name", "No debería"))
                .post("/api/admin/employees")
                .then().statusCode(403).body("motivo", is("SIN_PERMISO"));
        given().cookie("admin_session", soporte).post("/api/admin/employees/" + empleado + "/deactivate")
                .then().statusCode(403);
    }

    @Test
    void adminCreaAdministradorasYCambiaSuRol() {
        String admin = sesionNueva("demo", "roles-admin-3@demo.test");
        String otra = sesionConRol(admin, "roles-otra-3@demo.test", "SUPPORT");
        int idOtra = idDe(admin, "roles-otra-3@demo.test");

        given().cookie("admin_session", admin).contentType(ContentType.JSON).body(Map.of("role", "READER"))
                .post("/api/admin/administrators/" + idOtra + "/role").then().statusCode(204);
        // Toma efecto en su próxima petición, sin volver a ingresar
        given().cookie("admin_session", otra).get("/api/admin/me").then().statusCode(200).body("role", is("READER"));

        given().cookie("admin_session", admin).post("/api/admin/administrators/" + idOtra + "/access-link")
                .then().statusCode(201).body("link", notNullValue());
        given().cookie("admin_session", admin).post("/api/admin/administrators/" + idOtra + "/deactivate")
                .then().statusCode(204);
        given().cookie("admin_session", otra).get("/api/admin/me").then().statusCode(401);
    }

    @Test
    void nadieCambiaSuPropioRolNiSeDaDeBaja() {
        String admin = sesionNueva("demo", "roles-admin-4@demo.test");
        int yo = idDe(admin, "roles-admin-4@demo.test");

        given().cookie("admin_session", admin).contentType(ContentType.JSON).body(Map.of("role", "READER"))
                .post("/api/admin/administrators/" + yo + "/role")
                .then().statusCode(409).body("motivo", is("OPERACION_SOBRE_SI_MISMA"));
        given().cookie("admin_session", admin).post("/api/admin/administrators/" + yo + "/deactivate")
                .then().statusCode(409).body("motivo", is("OPERACION_SOBRE_SI_MISMA"));
        given().cookie("admin_session", admin).get("/api/admin/me").then().statusCode(200).body("role", is("ADMIN"));
    }

    @Test
    void rolDesconocidoEsUnDatoNoValido() {
        String admin = sesionNueva("demo", "roles-admin-5@demo.test");
        crearAdministradora(admin, "roles-raro-5@demo.test", "SUPERADMIN")
                .then().statusCode(400).body("motivo", is("DATOS_NO_VALIDOS"));
    }

    @Test
    void noSeGestionanAdministradorasDeOtraEmpresa() {
        String adminDemo = sesionNueva("demo", "roles-admin-6@demo.test");
        String adminBeta = sesionNueva("beta", "roles-admin-6@beta.test");
        int idBeta = idDe(adminBeta, "roles-admin-6@beta.test");

        given().cookie("admin_session", adminDemo).contentType(ContentType.JSON).body(Map.of("role", "READER"))
                .post("/api/admin/administrators/" + idBeta + "/role")
                .then().statusCode(404).body("motivo", is("ADMINISTRADOR_NO_ENCONTRADO"));
        given().cookie("admin_session", adminDemo).post("/api/admin/administrators/" + idBeta + "/deactivate")
                .then().statusCode(404);
        given().cookie("admin_session", adminDemo).get("/api/admin/administrators")
                .then().statusCode(200).body("email", not(hasItem("roles-admin-6@beta.test")));
    }
}
