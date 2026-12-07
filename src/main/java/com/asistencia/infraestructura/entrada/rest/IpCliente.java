package com.asistencia.infraestructura.entrada.rest;

import io.vertx.core.http.HttpServerRequest;

/** IP del cliente según el proxy (X-Forwarded-For). Nunca se toma del cuerpo de la petición. */
final class IpCliente {

    private IpCliente() {
    }

    static String de(HttpServerRequest request) {
        return request.remoteAddress() == null ? "desconocida" : request.remoteAddress().host();
    }
}
