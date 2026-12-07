package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.dominio.excepcion.AsistenciaException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Traduce los errores de negocio a HTTP. El dominio no sabe qué es un 401 ni un 403. */
@Provider
public class AsistenciaExceptionMapper implements ExceptionMapper<AsistenciaException> {

    @Override
    public Response toResponse(AsistenciaException e) {
        int estado;
        String mensaje;
        switch (e.motivo()) {
            case CREDENCIALES_INVALIDAS -> { estado = 401; mensaje = "Código o PIN incorrectos."; }
            case EQUIPO_NO_AUTORIZADO -> { estado = 401; mensaje = "Este equipo no está registrado."; }
            case FUERA_DE_RED -> { estado = 403; mensaje = "El celular y la tablet no están en la misma red."; }
            // 403: sabemos quién es (cookie o token válidos), pero ya no está autorizado
            case EMPLEADO_INACTIVO -> { estado = 403; mensaje = "Tu usuario está desactivado. Consulta con Recursos Humanos."; }
            case TOKEN_NO_EXISTE -> { estado = 422; mensaje = "Código QR no válido."; }
            case TOKEN_VENCIDO -> { estado = 422; mensaje = "El código venció. Muestra el nuevo."; }
            case TOKEN_YA_USADO -> { estado = 422; mensaje = "Este código ya se usó."; }
            // 409: la solicitud es válida, pero choca con el estado del empleado (acaba de marcar)
            case MARCACION_MUY_SEGUIDA -> { estado = 409;
                mensaje = "Ya registraste tu marcación hace un momento. Espera un minuto para volver a marcar."; }
            default -> { estado = 400; mensaje = "Solicitud no válida."; }
        }
        return Response.status(estado)
                .type(MediaType.APPLICATION_JSON)
                .entity(new ErrorApi(e.motivo().name(), mensaje))
                .build();
    }
}
