package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.infraestructura.configuracion.AsistenciaConfig;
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
import java.security.NoSuchAlgorithmException;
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

    /** Lista explícita: solo la interfaz genérica del empleado. Nunca la API, el validador ni el supervisor. */
    static final List<String> ARCHIVOS = List.of(
            "index.html",
            "manifest.json",
            "css/estilos.css",
            "js/empleado.js",
            "js/pwa.js",
            "js/api.js",
            "js/tiempo.js",
            "vendor/qrcode.js",
            "img/icono.svg",
            "img/pwa/icon-192.png",
            "img/pwa/icon-512.png",
            "img/pwa/apple-touch-icon.png");

    private final String contenido;

    public ServiceWorkerResource(AsistenciaConfig config) {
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
        MessageDigest sha = sha256();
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

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM siempre trae SHA-256", e);
        }
    }
}
