package com.asistencia;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static com.asistencia.AdminTestSupport.LLAVE_OPERADOR;
import static com.asistencia.AdminTestSupport.sesionNueva;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.nullValue;

/**
 * Modo escritorio: el celular registrado escanea el QR de la PC del mismo empleado y marca con su ubicación.
 * Oficina de prueba en (-2.17, -79.92) con radio de 150 m. Cada prueba usa su propia empresa.
 */
@QuarkusTest
class DeskPunchTest {

    static final double LAT = -2.17;
    static final double LNG = -79.92;
    private static final String PIN = "7395";
    private static final String FOTO = "/9j/4AAQSkZJRgABAQAAAQABAAD/2Q==";   // un JPEG mínimo en base64

    @Inject
    TestClock reloj;

    /** Las dos sesiones del empleado y la cookie de su celular registrado. */
    record Empleado(String pc, String celular, String dispositivo) {
    }

    private static RequestSpecification operador() {
        return given().header("X-Operator-Key", LLAVE_OPERADOR).contentType(ContentType.JSON);
    }

    /** Empresa en modo escritorio con una ADMIN; devuelve la sesión de la ADMIN. */
    static String empresaEnEscritorio(String empresa) {
        operador().body(Map.of("code", empresa, "name", "Empresa " + empresa)).post("/api/operator/companies")
                .then().statusCode(201);
        operador().body(Map.of("latitude", LAT, "longitude", LNG, "radiusM", 150))
                .put("/api/operator/companies/" + empresa + "/desk-settings").then().statusCode(200);
        return sesionNueva(empresa, "admin@" + empresa + ".test");
    }

    /** Alta del empleado, PIN propio definido en la PC, y celular registrado. */
    static Empleado empleado(String empresa, String admin, String codigo) {
        String temporal = given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("code", codigo, "name", "Empleado " + codigo)).post("/api/admin/employees")
                .then().statusCode(201).extract().path("temporaryPin");
        String pc = loginPc(empresa, codigo, temporal).getCookie("sesion_pc");
        given().cookie("sesion_pc", pc).contentType(ContentType.JSON).body(Map.of("pin", PIN))
                .post("/api/escritorio/pin").then().statusCode(204);
        pc = loginPc(empresa, codigo, PIN).getCookie("sesion_pc");
        Response celular = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", empresa, "codigo", codigo, "pin", PIN)).post("/api/login");
        celular.then().statusCode(200);
        PrivacyTestSupport.aceptarAviso(celular.getCookie("sesion"));
        return new Empleado(pc, celular.getCookie("sesion"), celular.getCookie("dispositivo"));
    }

    private static Response loginPc(String empresa, String codigo, String pin) {
        Response respuesta = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", empresa, "codigo", codigo, "pin", pin)).post("/api/escritorio/login");
        respuesta.then().statusCode(200);
        return respuesta;
    }

    static String qrDeLaPc(Empleado e) {
        return given().cookie("sesion_pc", e.pc()).header("X-Forwarded-For", "192.0.2.50").post("/api/escritorio/qr")
                .then().statusCode(200).extract().path("token");
    }

    static Response marcar(Empleado e, String token, Double lat, Double lng) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("token", token);
        cuerpo.put("latitud", lat);
        cuerpo.put("longitud", lng);
        cuerpo.put("precisionM", lat == null ? null : 18);
        cuerpo.put("foto", FOTO);
        RequestSpecification peticion = given().contentType(ContentType.JSON).body(cuerpo).cookie("sesion", e.celular());
        if (e.dispositivo() != null) {
            peticion = peticion.cookie("dispositivo", e.dispositivo());
        }
        return peticion.post("/api/marcar");
    }

    @Test
    void enLaOficinaMarcaEntradaYLuegoSalida() {
        String admin = empresaEnEscritorio("mc-ok");
        Empleado ana = empleado("mc-ok", admin, "A1");

        marcar(ana, qrDeLaPc(ana), LAT + 0.0005, LNG)   // ~55 m
                .then().statusCode(200).body("tipo", is("ENTRADA")).body("fueraDeZona", is(false))
                .body("distanciaM", greaterThan(40)).body("distanciaM", lessThanOrEqualTo(70));

        // Antes del intervalo mínimo: 409, y ese token no se gasta
        String segundo = qrDeLaPc(ana);
        marcar(ana, segundo, LAT, LNG).then().statusCode(409).body("motivo", is("MARCACION_MUY_SEGUIDA"));

        reloj.adelantar(Duration.ofSeconds(61));
        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200).body("tipo", is("SALIDA"));
    }

    @Test
    void laFotoDelCelularQuedaEnLaMarcacionYSinFotoTambienSeRegistra() {
        String admin = empresaEnEscritorio("mc-foto");
        Empleado ana = empleado("mc-foto", admin, "F1");
        Empleado beto = empleado("mc-foto", admin, "F2");

        marcar(ana, qrDeLaPc(ana), LAT, LNG).then().statusCode(200);
        // La cámara frontal pudo fallar: la marcación se registra igual, sin foto
        Map<String, Object> sinFoto = new HashMap<>(Map.of("token", qrDeLaPc(beto), "latitud", LAT, "longitud", LNG));
        given().contentType(ContentType.JSON).body(sinFoto).cookie("sesion", beto.celular())
                .cookie("dispositivo", beto.dispositivo()).post("/api/marcar").then().statusCode(200);

        given().cookie("admin_session", admin).get("/api/admin/daily-report").then().statusCode(200)
                .body("find { it.nombre == 'Empleado F1' }.conFoto", is(true))
                .body("find { it.nombre == 'Empleado F2' }.conFoto", is(false));
    }

    @Test
    void elReporteDiceDesdeDondeSeMarco() {
        String admin = empresaEnEscritorio("mc-reporte");
        Empleado ana = empleado("mc-reporte", admin, "R1");
        Empleado beto = empleado("mc-reporte", admin, "R2");

        marcar(ana, qrDeLaPc(ana), LAT + 0.0005, LNG).then().statusCode(200);
        marcar(beto, qrDeLaPc(beto), null, null).then().statusCode(200);

        given().cookie("admin_session", admin).get("/api/admin/daily-report").then().statusCode(200)
                .body("find { it.nombre == 'Empleado R1' }.origen", is("DESK"))
                .body("find { it.nombre == 'Empleado R1' }.ubicacion.latitud", is((float) (LAT + 0.0005)))
                .body("find { it.nombre == 'Empleado R1' }.ubicacion.precisionM", is(18))
                .body("find { it.nombre == 'Empleado R1' }.ubicacion.distanciaM", greaterThan(40))
                .body("find { it.nombre == 'Empleado R1' }.ubicacion.fueraDeZona", is(false))
                .body("find { it.nombre == 'Empleado R2' }.ubicacion.latitud", nullValue())
                .body("find { it.nombre == 'Empleado R2' }.ubicacion.fueraDeZona", is(true));
    }

    @Test
    void lejosOSinUbicacionSeRegistraFueraDeZona() {
        String admin = empresaEnEscritorio("mc-lejos");
        Empleado ana = empleado("mc-lejos", admin, "A1");
        Empleado beto = empleado("mc-lejos", admin, "B1");

        marcar(ana, qrDeLaPc(ana), LAT + 0.01, LNG)   // ~1,1 km
                .then().statusCode(200).body("fueraDeZona", is(true)).body("distanciaM", greaterThan(1000));
        marcar(beto, qrDeLaPc(beto), null, null)
                .then().statusCode(200).body("fueraDeZona", is(true)).body("distanciaM", nullValue());
    }

    @Test
    void elQrDeLaPcDeOtroEmpleadoNoSirveYNoSeGasta() {
        String admin = empresaEnEscritorio("mc-otro");
        Empleado ana = empleado("mc-otro", admin, "A1");
        Empleado beto = empleado("mc-otro", admin, "B1");

        String deAna = qrDeLaPc(ana);
        marcar(beto, deAna, LAT, LNG).then().statusCode(422).body("motivo", is("TOKEN_DE_OTRO_EMPLEADO"));
        marcar(ana, deAna, LAT, LNG).then().statusCode(200);   // seguía sin usar
        marcar(ana, deAna, LAT, LNG).then().statusCode(422).body("motivo", is("TOKEN_YA_USADO"));
    }

    @Test
    void sinElCelularRegistradoNoMarca() {
        String admin = empresaEnEscritorio("mc-celular");
        Empleado ana = empleado("mc-celular", admin, "A1");
        Empleado sinCookie = new Empleado(ana.pc(), ana.celular(), null);
        Empleado otraCookie = new Empleado(ana.pc(), ana.celular(), "otro-celular");

        String token = qrDeLaPc(ana);
        marcar(sinCookie, token, LAT, LNG).then().statusCode(403).body("motivo", is("DISPOSITIVO_NO_REGISTRADO"));
        marcar(otraCookie, token, LAT, LNG).then().statusCode(403).body("motivo", is("DISPOSITIVO_NO_REGISTRADO"));
        marcar(ana, token, LAT, LNG).then().statusCode(200);
    }

    @Test
    void unTokenVencidoNoSirve() {
        String admin = empresaEnEscritorio("mc-vencido");
        Empleado ana = empleado("mc-vencido", admin, "A1");
        String token = qrDeLaPc(ana);
        reloj.adelantar(Duration.ofSeconds(16));
        marcar(ana, token, LAT, LNG).then().statusCode(422).body("motivo", is("TOKEN_VENCIDO"));
    }

    @Test
    void unaSolaFormaDeMarcarYElQrDelCelularNoSeEscaneaConElCelular() {
        String admin = empresaEnEscritorio("mc-qr-cel");
        Empleado ana = empleado("mc-qr-cel", admin, "A1");
        // Quien marca desde su PC no pide el QR del celular
        given().cookie("sesion", ana.celular()).post("/api/qr/token")
                .then().statusCode(403).body("motivo", is("MARCA_DESDE_SU_PC"));

        // Un compañero que marca con la tablet sí; su QR no sirve para /api/marcar
        String temporal = given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("code", "T1", "name", "Con tablet", "punchMode", "TABLET")).post("/api/admin/employees")
                .then().statusCode(201).extract().path("temporaryPin");
        String sesion = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", "mc-qr-cel", "codigo", "T1", "pin", temporal)).post("/api/login")
                .then().statusCode(200).extract().cookie("sesion");
        given().cookie("sesion", sesion).contentType(ContentType.JSON).body(Map.of("pin", PIN)).post("/api/pin")
                .then().statusCode(204);
        PrivacyTestSupport.aceptarAviso(sesion);
        String delCelular = given().cookie("sesion", sesion).post("/api/qr/token")
                .then().statusCode(200).extract().path("token");
        marcar(ana, delCelular, LAT, LNG).then().statusCode(422).body("motivo", is("TOKEN_NO_EXISTE"));
    }

    @Test
    void elQrDeOtraEmpresaNoExiste() {
        Empleado ana = empleado("mc-emp-a", empresaEnEscritorio("mc-emp-a"), "A1");
        Empleado beto = empleado("mc-emp-b", empresaEnEscritorio("mc-emp-b"), "B1");
        marcar(ana, qrDeLaPc(beto), LAT, LNG).then().statusCode(422).body("motivo", is("TOKEN_NO_EXISTE"));
    }

    @Test
    void laTabletNoAceptaElQrDeLaPc() {
        String admin = empresaEnEscritorio("mc-tablet");
        Empleado ana = empleado("mc-tablet", admin, "A1");
        String llave = operador().body(Map.of("name", "Tablet")).post("/api/operator/companies/mc-tablet/devices")
                .then().statusCode(201).extract().path("key");
        given().header("X-Llave-Equipo", llave).header("X-Forwarded-For", "192.0.2.50").contentType(ContentType.JSON)
                .body(Map.of("token", qrDeLaPc(ana))).post("/api/validar")
                .then().statusCode(422).body("motivo", is("TOKEN_NO_EXISTE"));
    }

    @Test
    void enModoTabletNoSeMarcaDesdeElCelular() {
        String empresa = "mc-modo-tablet";
        operador().body(Map.of("code", empresa, "name", "Empresa " + empresa)).post("/api/operator/companies")
                .then().statusCode(201);
        String admin = sesionNueva(empresa, "admin@" + empresa + ".test");
        String temporal = given().cookie("admin_session", admin).contentType(ContentType.JSON)
                .body(Map.of("code", "T1", "name", "Tablet Uno")).post("/api/admin/employees")
                .then().statusCode(201).extract().path("temporaryPin");
        String sesion = given().contentType(ContentType.JSON)
                .body(Map.of("empresa", empresa, "codigo", "T1", "pin", temporal)).post("/api/login")
                .then().statusCode(200).extract().cookie("sesion");
        given().cookie("sesion", sesion).contentType(ContentType.JSON).body(Map.of("pin", PIN)).post("/api/pin")
                .then().statusCode(204);

        marcar(new Empleado(null, sesion, null), "dcc7b458-199c-4060-a68a-b06afa634b64", LAT, LNG)
                .then().statusCode(403).body("motivo", is("EMPRESA_EN_MODO_TABLET"));
    }

    @Test
    void coordenadasFueraDeRangoSon400() {
        String admin = empresaEnEscritorio("mc-rango");
        Empleado ana = empleado("mc-rango", admin, "A1");
        marcar(ana, qrDeLaPc(ana), 91.0, LNG).then().statusCode(400).body("motivo", is("DATOS_NO_VALIDOS"));
    }

    @Test
    void sinSesionDelCelularEs401() {
        given().contentType(ContentType.JSON).body(Map.of("token", "dcc7b458-199c-4060-a68a-b06afa634b64"))
                .post("/api/marcar").then().statusCode(401).body("motivo", is("SESION_INVALIDA"));
    }
}
