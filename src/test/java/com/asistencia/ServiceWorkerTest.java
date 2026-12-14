package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;

@QuarkusTest
class ServiceWorkerTest {

    @Test
    void seSirveComoJavascriptYSeRevalida() {
        given().get("/sw.js")
                .then().statusCode(200)
                .contentType(containsString("javascript"))
                .header("Cache-Control", is("no-cache"));
    }

    @Test
    void tieneUnaVersionDerivadaDeLosArchivos() {
        given().get("/sw.js")
                .then().body(matchesPattern("(?s)^const VERSION = \"[0-9a-f]{12}\";.*"));
    }

    @Test
    void laVersionDeLaAppSeInformaEnApiVersion() {
        String version = given().get("/sw.js").then().extract().asString().substring(17, 29);
        given().get("/api/version").then().statusCode(200).body("app", is(version));
    }

    @Test
    void noPideTodosLosArchivosDeGolpeYReintenta() {
        // Un proxy con límite de peticiones respondía 429 a cache.addAll y la versión nueva nunca llegaba
        given().get("/sw.js")
                .then().body(allOf(
                        not(containsString("addAll")),
                        containsString("const SIMULTANEOS = 4;"),
                        containsString("status !== 429")));
    }

    @Test
    void soloGuardaLaInterfazDelEmpleado() {
        given().get("/sw.js")
                .then().body(allOf(
                        containsString("\"index.html\""),
                        containsString("\"js/empleado/main.js\""),
                        containsString("\"js/shared/api.js\""),
                        not(containsString("\"validador.html\"")),
                        not(containsString("\"panel.html\"")),
                        not(containsString("\"activar.html\"")),
                        not(containsString("js/validador/")),
                        not(containsString("js/panel/")),
                        not(containsString("escritorio")),
                        not(containsString("\"api/"))));
    }
}
