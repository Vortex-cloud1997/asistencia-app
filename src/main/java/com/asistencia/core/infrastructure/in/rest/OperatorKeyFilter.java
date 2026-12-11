package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.ext.Provider;

/** Exige la llave del operador en todo endpoint marcado con {@link OperatorOnly}. */
@Provider
@OperatorOnly
@Priority(Priorities.AUTHENTICATION)
public class OperatorKeyFilter implements ContainerRequestFilter {

    static final String KEY_HEADER = "X-Operator-Key";

    private final OperatorKeyVerifier verifier;

    public OperatorKeyFilter(OperatorKeyVerifier verifier) {
        this.verifier = verifier;
    }

    @Override
    public void filter(ContainerRequestContext request) {
        if (!verifier.isValid(request.getHeaderString(KEY_HEADER))) {
            throw new AttendanceException(Reason.OPERADOR_NO_AUTORIZADO);
        }
    }
}
