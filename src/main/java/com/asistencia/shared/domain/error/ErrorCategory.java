package com.asistencia.shared.domain.error;

/**
 * Qué clase de rechazo es, sin hablar de HTTP: el dominio dice "no existe" o "ya existe";
 * el adaptador REST decide que eso es un 404 o un 409.
 */
public enum ErrorCategory {
    /** Datos mal formados o que no cumplen una regla de formato. */
    INVALID_INPUT,
    /** No se sabe quién es: sin sesión, sesión vencida, credenciales o llave incorrectas. */
    UNAUTHENTICATED,
    /** Se sabe quién es, pero no puede hacer esto. */
    FORBIDDEN,
    NOT_FOUND,
    /** Choca con el estado actual: ya existe, ya se hizo, todavía no se puede. */
    CONFLICT,
    /** La petición está bien formada, pero lo que trae no sirve (p. ej. un QR vencido). */
    UNPROCESSABLE,
    TOO_MANY_REQUESTS
}
