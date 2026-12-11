package com.asistencia.shared.domain.error;

/** Rechazo de negocio. El adaptador REST lo traduce a HTTP según la categoría de su código. */
public class DomainException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient ErrorCode code;

    public DomainException(ErrorCode code) {
        super(code.name());
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
