package com.asistencia.shared.infrastructure.rest;

import com.asistencia.shared.domain.error.DomainException;
import com.asistencia.shared.domain.error.ErrorCategory;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Traduce cualquier rechazo de negocio, de cualquier módulo, a una respuesta HTTP con {@link ApiError}. */
@Provider
public class DomainExceptionMapper implements ExceptionMapper<DomainException> {

    @Override
    public Response toResponse(DomainException e) {
        return Response.status(statusOf(e.code().category()))
                .type(MediaType.APPLICATION_JSON)
                .entity(new ApiError(e.code().name(), e.code().message()))
                .build();
    }

    static int statusOf(ErrorCategory category) {
        return switch (category) {
            case INVALID_INPUT -> 400;
            case UNAUTHENTICATED -> 401;
            case FORBIDDEN -> 403;
            case NOT_FOUND -> 404;
            case CONFLICT -> 409;
            case UNPROCESSABLE -> 422;
            case TOO_MANY_REQUESTS -> 429;
        };
    }
}
