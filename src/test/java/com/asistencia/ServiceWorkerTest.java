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
