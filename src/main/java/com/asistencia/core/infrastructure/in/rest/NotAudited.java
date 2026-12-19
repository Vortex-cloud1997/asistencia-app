package com.asistencia.core.infrastructure.in.rest;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Un endpoint de escritura del panel o del operador que, a propósito, no deja fila en la bitácora. La razón queda
 * escrita aquí, a la vista de quien revise el código, y no escondida en una lista de la prueba.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface NotAudited {

    /** Por qué no se audita. */
    String reason();
}
