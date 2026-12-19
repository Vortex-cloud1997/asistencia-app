package com.asistencia.core.infrastructure.in.rest;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declara que este endpoint de escritura deja su fila en la bitácora. La fila la escribe el caso de uso (en la
 * misma transacción y con el antes → después); esta marca es lo que revisa {@code AuditCoverageTest} para que
 * ningún endpoint nuevo del panel o del operador quede sin auditar por olvido.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Audited {
}
