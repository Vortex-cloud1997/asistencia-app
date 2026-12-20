package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

@QuarkusTest
class AppManifestTest {

    @Test
    void laEmpresaSeConservaSinSesionYSinCambiarLaIdentidadDeLaApp() {
        for (String empresa : new String[]{"demo", "beta", "demo"}) {
            given().queryParam("empresa", empresa).get("/app.webmanifest")
                    .then().statusCode(200)
                    .contentType("application/manifest+json")
                    .header("Cache-Control", is("no-store"))
                    .body("start_url", is("./?empresa=" + empresa))
                    .body("id", is("./"))
                    .body("scope", is("./"))
                    .body("name", is("MarcaQR"))
                    .body("icons[0].src", is("img/pwa/icon-192.png"));
        }
    }

    @Test
    void sinEmpresaValidaNoSeEntregaUnManifiestoDeOtra() {
        given().get("/app.webmanifest").then().statusCode(404);
        given().queryParam("empresa", "no-existe").get("/app.webmanifest")
                .then().statusCode(404).body("motivo", is("EMPRESA_NO_ENCONTRADA"));
    }

    @Test
    void elManifiestoGenericoSigueDisponibleParaInstalacionesExistentes() {
        given().get("/manifest.json").then().statusCode(200)
                .body("id", is("./")).body("start_url", is("./"));
    }
}
