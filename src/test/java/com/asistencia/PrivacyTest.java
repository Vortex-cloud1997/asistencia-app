package com.asistencia;

import com.asistencia.core.domain.model.PrivacyNoticeTemplate;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static com.asistencia.DeskPunchTest.LAT;
import static com.asistencia.DeskPunchTest.LNG;
import static com.asistencia.DeskPunchTest.empleado;
import static com.asistencia.DeskPunchTest.empresaEnEscritorio;
import static com.asistencia.DeskPunchTest.marcar;
import static com.asistencia.DeskPunchTest.qrDeLaPc;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/**
 * Aviso de privacidad: nadie marca sin tocar «Entendido» en la versión vigente de SU empresa. Lo que publica una
 * empresa no se ve ni cambia nada en otra (comparten la base de datos).
 */
@QuarkusTest
class PrivacyTest {

    private static final String PIN = "7395";
    private static final String BASE = "base-" + PrivacyNoticeTemplate.VERSION;

    private static RequestSpecification panel(String sesion) {
        return given().cookie("admin_session", sesion).contentType(ContentType.JSON);
    }

    private static RequestSpecification celular(String sesion) {
        return given().cookie("sesion", sesion).contentType(ContentType.JSON);
    }

    /** Empleado que marca con la tablet, con su PIN propio y SIN aceptar el aviso. */
    private record ConTablet(int id, String sesion) {
    }

    private static ConTablet empleadoSinAceptar(String empresa, String admin, String codigo) {
        Response alta = panel(admin).body(Map.of("code", codigo, "name", "Empleado " + codigo, "punchMode", "TABLET"))
                .post("/api/admin/employees");
        alta.then().statusCode(201);
        String sesion = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", empresa, "codigo", codigo, "pin", alta.path("temporaryPin")))
                .post("/api/login").then().statusCode(200).extract().cookie("sesion");
        celular(sesion).body(Map.of("pin", PIN)).post("/api/pin").then().statusCode(204);
        return new ConTablet(alta.path("id"), sesion);
    }

    private static Response qr(String sesion) {
        return given().cookie("sesion", sesion).header("X-Forwarded-For", "192.0.2.60").post("/api/qr/token");
    }

    private static Response aceptar(String sesion, String version) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("version", version);
        return celular(sesion).body(cuerpo).post("/api/privacidad/aceptar");
    }

    private static Response publicar(String admin, String texto, String contacto, Integer dias, String version) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("text", texto);
        cuerpo.put("contact", contacto);
        cuerpo.put("retentionDays", dias);
        cuerpo.put("currentVersion", version);
        return panel(admin).body(cuerpo).post("/api/admin/privacy");
    }

    @Test
    void sinEntendidoNoHayQrYConEntendidoSi() {
        String admin = empresaEnEscritorio("pv-bloqueo");
        ConTablet ana = empleadoSinAceptar("pv-bloqueo", admin, "A1");

        given().cookie("sesion", ana.sesion()).get("/api/yo").then().statusCode(200).body("avisoPendiente", is(true));
        qr(ana.sesion()).then().statusCode(403).body("motivo", is("AVISO_PENDIENTE"));

        // La plantilla base, ya rellenada con los datos de su empresa
        given().cookie("sesion", ana.sesion()).get("/api/privacidad").then().statusCode(200)
                .body("version", is(BASE))
                .body("accepted", is(false))
                .body("text", containsString("Empresa pv-bloqueo"))
                .body("text", containsString("Recursos Humanos de Empresa pv-bloqueo"))
                .body("text", containsString("90 días"))
                .body("text", containsString("dirección de red (IP)"))
                .body("text", not(containsString("{")));

        aceptar(ana.sesion(), BASE).then().statusCode(200).body("accepted", is(true)).body("acceptedAt", notNullValue());
        aceptar(ana.sesion(), BASE).then().statusCode(200);   // tocar dos veces no hace daño
        given().cookie("sesion", ana.sesion()).get("/api/yo").then().body("avisoPendiente", is(false));
        qr(ana.sesion()).then().statusCode(200);

        panel(admin).get("/api/admin/privacy/employees/" + ana.id()).then().statusCode(200)
                .body("acceptedVersion", is(BASE)).body("upToDate", is(true));
    }

    @Test
    void aceptarUnaVersionQueNoEsLaVigenteDa409() {
        String admin = empresaEnEscritorio("pv-vieja");
        ConTablet ana = empleadoSinAceptar("pv-vieja", admin, "A1");

        aceptar(ana.sesion(), "empresa-1").then().statusCode(409).body("motivo", is("AVISO_CAMBIO"));
        aceptar(ana.sesion(), null).then().statusCode(409).body("motivo", is("AVISO_CAMBIO"));
        qr(ana.sesion()).then().statusCode(403).body("motivo", is("AVISO_PENDIENTE"));
        panel(admin).get("/api/admin/privacy/employees/" + ana.id()).then().statusCode(200)
                .body("acceptedVersion", nullValue()).body("upToDate", is(false)).body("currentVersion", is(BASE));
    }

    @Test
    void loQuePublicaUnaEmpresaNoTocaAOtra() {
        String adminA = empresaEnEscritorio("pv-aislado-a");
        String adminB = empresaEnEscritorio("pv-aislado-b");
        ConTablet a = empleadoSinAceptar("pv-aislado-a", adminA, "A1");
        ConTablet b = empleadoSinAceptar("pv-aislado-b", adminB, "B1");
        aceptar(a.sesion(), BASE).then().statusCode(200);
        aceptar(b.sesion(), BASE).then().statusCode(200);

        publicar(adminA, "Aviso propio de {empresa}. Contacto: {contacto}. Fotos: {dias} días.",
                "privacidad@a.test", 60, BASE).then().statusCode(200)
                .body("version", is("empresa-1"))
                .body("number", is(1))
                .body("byDefault", is(false))
                .body("publishedAt", notNullValue())
                .body("preview", is("Aviso propio de Empresa pv-aislado-a. Contacto: privacidad@a.test. Fotos: 60 días."));

        // Los empleados de A vuelven a ver el aviso antes de marcar
        given().cookie("sesion", a.sesion()).get("/api/yo").then().body("avisoPendiente", is(true));
        qr(a.sesion()).then().statusCode(403).body("motivo", is("AVISO_PENDIENTE"));
        given().cookie("sesion", a.sesion()).get("/api/privacidad").then()
                .body("version", is("empresa-1")).body("accepted", is(false))
                .body("text", containsString("Aviso propio de Empresa pv-aislado-a"));
        panel(adminA).get("/api/admin/privacy/employees/" + a.id()).then()
                .body("acceptedVersion", is(BASE)).body("upToDate", is(false)).body("currentVersion", is("empresa-1"));

        // En B nada cambió: sigue la base, con los datos de B
        given().cookie("sesion", b.sesion()).get("/api/yo").then().body("avisoPendiente", is(false));
        qr(b.sesion()).then().statusCode(200);
        given().cookie("sesion", b.sesion()).get("/api/privacidad").then()
                .body("version", is(BASE)).body("accepted", is(true))
                .body("text", containsString("Empresa pv-aislado-b"))
                .body("text", not(containsString("Aviso propio")))
                .body("text", not(containsString("pv-aislado-a")));
        panel(adminB).get("/api/admin/privacy").then().statusCode(200)
                .body("version", is(BASE)).body("byDefault", is(true))
                .body("text", not(containsString("Aviso propio")))
                .body("preview", not(containsString("pv-aislado-a")));

        // La ADMIN de B no ve a los empleados de A (ni al revés)
        panel(adminB).get("/api/admin/privacy/employees/" + a.id()).then().statusCode(404)
                .body("motivo", is("EMPLEADO_NO_ENCONTRADO"));
        panel(adminA).get("/api/admin/privacy/employees/" + b.id()).then().statusCode(404);

        // B publica su primera versión: es SU versión 1, aparte de la de A
        publicar(adminB, "Aviso de {empresa}", null, 90, BASE).then().statusCode(200).body("version", is("empresa-1"));
        given().cookie("sesion", b.sesion()).get("/api/privacidad").then().body("text", is("Aviso de Empresa pv-aislado-b"));
        given().cookie("sesion", a.sesion()).get("/api/privacidad").then()
                .body("text", containsString("Aviso propio de Empresa pv-aislado-a"));
    }

    @Test
    void publicarConUnaVersionViejaDa409YNoGuarda() {
        String admin = empresaEnEscritorio("pv-a-la-vez");
        publicar(admin, "Primera", null, 90, BASE).then().statusCode(200).body("version", is("empresa-1"));
        publicar(admin, "Segunda", null, 90, BASE).then().statusCode(409).body("motivo", is("AVISO_CAMBIO"));
        panel(admin).get("/api/admin/privacy").then().body("number", is(1)).body("text", is("Primera"));
        publicar(admin, "Segunda", null, 90, "empresa-1").then().statusCode(200).body("version", is("empresa-2"));
    }

    @Test
    void unBorradorMalNoSePublicaYLaVistaPreviaNoGuarda() {
        String admin = empresaEnEscritorio("pv-borrador");
        publicar(admin, "Aviso", null, 10, BASE).then().statusCode(400).body("motivo", is("AVISO_NO_VALIDO"));
        publicar(admin, "  ", null, 90, BASE).then().statusCode(400).body("motivo", is("AVISO_NO_VALIDO"));
        publicar(admin, "Aviso", null, null, BASE).then().statusCode(400).body("motivo", is("AVISO_NO_VALIDO"));

        panel(admin).body(Map.of("text", "Hola {empresa}, {dias} días, {contacto}", "retentionDays", 45))
                .post("/api/admin/privacy/preview").then().statusCode(200)
                .body("text", is("Hola Empresa pv-borrador, 45 días, Recursos Humanos de Empresa pv-borrador"));
        panel(admin).body(Map.of("text", "Hola", "retentionDays", 400)).post("/api/admin/privacy/preview")
                .then().statusCode(400).body("motivo", is("AVISO_NO_VALIDO"));
        panel(admin).get("/api/admin/privacy").then().body("byDefault", is(true)).body("retentionDays", is(90));
    }

    @Test
    void publicarQuedaEnLaBitacora() {
        String admin = empresaEnEscritorio("pv-bitacora");
        publicar(admin, "Aviso", "dpo@pv.test", 60, BASE).then().statusCode(200);
        panel(admin).get("/api/admin/audit?action=PRIVACY_NOTICE_PUBLISHED").then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].changes.version.before", is(BASE))
                .body("[0].changes.version.after", is("empresa-1"))
                .body("[0].changes.retentionDays.before", is(90))
                .body("[0].changes.retentionDays.after", is(60))
                .body("[0].changes.contact.after", is("dpo@pv.test"));
    }

    @Test
    void enElModoEscritorioUnAvisoNuevoTambienFrenaLaMarca() {
        String admin = empresaEnEscritorio("pv-escritorio");
        DeskPunchTest.Empleado ana = empleado("pv-escritorio", admin, "A1");   // ya aceptó la base
        publicar(admin, "Aviso nuevo de {empresa}", null, 90, BASE).then().statusCode(200);

        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(403).body("motivo", is("AVISO_PENDIENTE"));
        aceptar(ana.celular(), "empresa-1").then().statusCode(200);
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("ENTRADA"));
    }
}
