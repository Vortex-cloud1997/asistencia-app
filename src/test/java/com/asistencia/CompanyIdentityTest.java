package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
class CompanyIdentityTest {

    @Test
    void laIdentidadDeUnaEmpresaActivaEsPublica() {
        given().get("/api/empresas/demo")
                .then().statusCode(200).body("code", is("demo")).body("name", is("Empresa demo"));
    }

    @Test
    void unaEmpresaInexistenteNoTieneIdentidad() {
        given().get("/api/empresas/no-existe")
                .then().statusCode(404).body("motivo", is("EMPRESA_NO_ENCONTRADA"));
    }

    @Test
    void elPerfilSaleDeLaSesionDelServidor() {
        String sesion = sesion();

        given().cookie("sesion", sesion).get("/api/yo")
                .then().statusCode(200)
                .body("codigo", is("0115"))
                .body("empresa.code", is("demo"))
                .body("pinHash", nullValue());
    }

    @Test
    void sinSesionNoHayPerfil() {
        given().get("/api/yo").then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
    }

    @Test
    void elServidorIndicaCuandoRenovarElQr() {
        given().cookie("sesion", sesion()).header("X-Forwarded-For", "192.0.2.150")
                .post("/api/qr/token")
                .then().statusCode(200).body("renovarEnSegundos", greaterThan(0));
    }

    @Test
    void laApiNuncaSeGuardaEnCache() {
        given().get("/api/empresas/demo").then().header("Cache-Control", is("no-store"));
    }

    @Test
    void lasPaginasSeRevalidan() {
        given().get("/index.html").then().statusCode(200).header("Cache-Control", is("no-cache"));
        given().get("/js/empleado/main.js").then().statusCode(200).header("Cache-Control", is("no-cache"));
        given().get("/js/shared/api.js").then().statusCode(200).header("Cache-Control", is("no-cache"));
    }

    @Test
    void elManifestSeSirveConSuTipo() {
        given().get("/manifest.json")
                .then().statusCode(200)
                .contentType(containsString("json"))
                .header("Cache-Control", is("no-cache"))
                .body("name", is("MarcaQR"));
    }

    @Test
    void laVersionEstaDisponibleParaSoporte() {
        given().get("/api/version").then().statusCode(200).body("version", notNullValue());
    }

    private static String sesion() {
        Response respuesta = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", "demo", "codigo", "0115", "pin", "1234"))
                .post("/api/login");
        respuesta.then().statusCode(200).body("empresa.code", is("demo"));
        PrivacyTestSupport.aceptarAviso(respuesta.getCookie("sesion"));
        return respuesta.getCookie("sesion");
    }
}
