package com.asistencia.core.infrastructure.in.rest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Endpoint del panel que puede usar cualquier rol (p. ej. ver el propio perfil). Es una decisión explícita. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface AnyAdminRole {
}
