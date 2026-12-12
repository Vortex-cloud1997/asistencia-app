package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.domain.model.Permission;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Permiso que pide un endpoint del panel ({@link AdminOnly}). En el método manda sobre la clase.
 * Sin esta anotación (ni {@link AnyAdminRole}) el endpoint se niega: olvidarla nunca deja la puerta abierta.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface RequiresPermission {
    Permission value();
}
