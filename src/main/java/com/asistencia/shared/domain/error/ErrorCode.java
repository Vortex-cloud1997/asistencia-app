package com.asistencia.shared.domain.error;

/**
 * Código de un rechazo de negocio. Cada módulo lo implementa con un enum propio, así ningún módulo
 * necesita conocer los errores de otro.
 */
public interface ErrorCode {

    /** Identificador estable que viaja al cliente como {@code motivo}. Lo da el enum. */
    String name();

    ErrorCategory category();

    /** Texto listo para mostrar al usuario. */
    String message();
}
