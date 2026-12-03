package com.asistencia.infraestructura.entrada.rest;

import io.vertx.core.http.HttpServerRequest;

/**
 * La IP del usuario. Con quarkus.http.proxy.proxy-address-forwarding=true, Quarkus ya la toma
 * de X-Forwarded-For. Nunca se lee de un campo que mande el cliente en el cuerpo.
 */
final class IpCliente {

    private IpCliente() {
    }

    static String de(HttpServerRequest request) {
        return request.remoteAddress() == null ? "desconocida" : request.remoteAddress().host();
    }
}
