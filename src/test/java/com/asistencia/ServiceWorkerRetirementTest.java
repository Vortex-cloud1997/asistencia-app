package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

/** Procedimiento correctivo: con el service worker desactivado, sw.js se desinstala solo. */
@QuarkusTest
@TestProfile(ServiceWorkerRetirementTest.WithoutServiceWorker.class)
class ServiceWorkerRetirementTest {

    public static class WithoutServiceWorker implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("asistencia.pwa.service-worker", "false");
        }
    }

    @Test
    void entregaUnWorkerQueSeDesinstala() {
        given().get("/sw.js")
                .then().statusCode(200)
                .body(containsString("unregister()"))
                .body(not(containsString("const VERSION")));
    }

    @Test
    void apiVersionNoInformaVersionDeLaApp() {
        given().get("/api/version").then().statusCode(200).body("app", nullValue());
    }
}
