package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.shared.infrastructure.security.Fingerprints;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service worker de la app del empleado. Se genera aquí para que su contenido cambie con cada versión:
 * VERSION es la huella de los archivos de la lista, así cualquier cambio llega a los teléfonos.
 */
@Path("/sw.js")
@Tag(name = "Diagnóstico")
public class ServiceWorkerResource {

    /**
     * Lista explícita: solo la interfaz genérica del empleado. Nunca la API, el validador ni el supervisor.
     * Debe incluir TODOS los módulos que importa js/empleado/main.js: si falta uno, la app falla sin conexión.
     */
    static final List<String> ARCHIVOS = List.of(
            "index.html",
            "manifest.json",
            "css/estilos.css",
            "js/empleado/main.js",
            "js/empleado/model.js",
            "js/empleado/presenter.js",
            "js/empleado/view.js",
            "js/empleado/pwa.js",
            "js/shared/almacen.js",
            "js/shared/api.js",
            "js/shared/dom.js",
            "js/shared/identidad.js",
            "js/shared/pin.js",
            "js/shared/qr.js",
            "js/shared/tiempo.js",
            "js/shared/ubicacion.js",
            "vendor/qrcode.js",
            "vendor/qr-scanner.min.js",          // modo escritorio: escanear el código de la PC
            "vendor/qr-scanner-worker.min.js",   // lo carga qr-scanner.min.js con import() dinámico
            "img/icono.svg",
            "img/pwa/icon-192.png",
            "img/pwa/icon-512.png",
            "img/pwa/apple-touch-icon.png");

    private final String contenido;

    public ServiceWorkerResource(AttendanceConfig config) {
        this.contenido = config.pwa().serviceWorker() ? generar() : leer("pwa/sw-retiro.js");
    }

    @GET
    @Produces("text/javascript; charset=utf-8")
    @Operation(summary = "Service worker de MarcaQR", description = "Lo registra la app del empleado.")
    public String serviceWorker() {
        return contenido;
    }

    private static String generar() {
        String plantilla = leer("pwa/sw-plantilla.js");
        MessageDigest sha = Fingerprints.newSha256();
        sha.update(plantilla.getBytes(StandardCharsets.UTF_8));
        for (String archivo : ARCHIVOS) {
            sha.update(bytes("META-INF/resources/" + archivo));   // falla al arrancar si falta uno
        }
        String version = HexFormat.of().formatHex(sha.digest()).substring(0, 12);
        String lista = ARCHIVOS.stream().map(a -> "\"" + a + "\"").collect(Collectors.joining(", "));
        return "const VERSION = \"" + version + "\";\nconst ARCHIVOS = [" + lista + "];\n\n" + plantilla;
    }

    private static String leer(String recurso) {
        return new String(bytes(recurso), StandardCharsets.UTF_8);
    }

    private static byte[] bytes(String recurso) {
        try (InputStream entrada = Thread.currentThread().getContextClassLoader().getResourceAsStream(recurso)) {
            if (entrada == null) {
                throw new IllegalStateException("Falta el recurso del service worker: " + recurso);
            }
            return entrada.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
