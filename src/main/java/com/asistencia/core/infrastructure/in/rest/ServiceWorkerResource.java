package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.infrastructure.config.AttendanceConfig;
import com.asistencia.shared.infrastructure.security.Fingerprints;
import jakarta.inject.Singleton;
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
@Singleton   // explícito: VersionResource lo inyecta para informar la versión de la app
public class ServiceWorkerResource {

    /**
     * Lista explícita: solo la interfaz genérica del empleado. Nunca la API, el validador ni el supervisor.
     * Debe incluir TODOS los módulos que importa js/empleado/main.js: si falta uno, la app falla sin conexión.
     */
    static final List<String> ARCHIVOS = List.of(
            "index.html",
            "manifest.json",
            "css/estilos.css",
            "vendor/fuentes/atkinson-hyperlegible-next-latin-400-normal.woff2",   // las pide estilos.css
            "vendor/fuentes/atkinson-hyperlegible-next-latin-600-normal.woff2",
            "vendor/fuentes/atkinson-hyperlegible-next-latin-700-normal.woff2",
            "vendor/fuentes/barlow-semi-condensed-latin-500-normal.woff2",
            "vendor/fuentes/barlow-semi-condensed-latin-600-normal.woff2",
            "js/empleado/main.js",
            "js/empleado/manifest.js",   // selección temprana del manifiesto, también con la interfaz en caché
            "js/empleado/asistencia.js",
            "js/empleado/model.js",
            "js/empleado/presenter.js",
            "js/empleado/view.js",
            "js/empleado/pwa.js",
            "js/shared/almacen.js",
            "js/shared/api.js",
            "js/shared/dom.js",
            "js/shared/etiquetas.js",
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
    private final String version;   // null con el service worker de retiro

    public ServiceWorkerResource(AttendanceConfig config) {
        if (config.pwa().serviceWorker()) {
            String plantilla = leer("pwa/sw-plantilla.js");
            this.version = huella(plantilla);
            String lista = ARCHIVOS.stream().map(a -> "\"" + a + "\"").collect(Collectors.joining(", "));
            this.contenido = "const VERSION = \"" + version + "\";\nconst ARCHIVOS = [" + lista + "];\n\n" + plantilla;
        } else {
            this.version = null;
            this.contenido = leer("pwa/sw-retiro.js");
        }
    }

    /** La versión de la app del empleado que tiene que terminar en los teléfonos (null si se está retirando). */
    public String version() {
        return version;
    }

    @GET
    @Produces("text/javascript; charset=utf-8")
    @Operation(summary = "Service worker de MarcaQR", description = "Lo registra la app del empleado.")
    public String serviceWorker() {
        return contenido;
    }

    /** Huella de la plantilla y de cada archivo de la lista: cualquier cambio da una versión nueva. */
    private static String huella(String plantilla) {
        MessageDigest sha = Fingerprints.newSha256();
        sha.update(plantilla.getBytes(StandardCharsets.UTF_8));
        for (String archivo : ARCHIVOS) {
            sha.update(bytes("META-INF/resources/" + archivo));   // falla al arrancar si falta uno
        }
        return HexFormat.of().formatHex(sha.digest()).substring(0, 12);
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
