package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Permission;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.ext.Provider;

import java.lang.reflect.Method;

/**
 * Después de {@link AdminSessionFilter} (que sabe quién es), revisa si su rol trae el permiso que pide el
 * endpoint. Sin sesión ya respondió 401; aquí, sin permiso, 403 {@code SIN_PERMISO}.
 */
@Provider
@AdminOnly
@Priority(Priorities.AUTHORIZATION)
public class PermissionFilter implements ContainerRequestFilter {

    @Context
    ResourceInfo recurso;

    private final CurrentAdministratorHolder administradora;

    public PermissionFilter(CurrentAdministratorHolder administradora) {
        this.administradora = administradora;
    }

    @Override
    public void filter(ContainerRequestContext peticion) {
        Method metodo = recurso.getResourceMethod();
        Class<?> clase = recurso.getResourceClass();
        if (metodo.isAnnotationPresent(AnyAdminRole.class)
                || (!metodo.isAnnotationPresent(RequiresPermission.class) && clase.isAnnotationPresent(AnyAdminRole.class))) {
            return;
        }
        RequiresPermission pedido = metodo.isAnnotationPresent(RequiresPermission.class)
                ? metodo.getAnnotation(RequiresPermission.class)
                : clase.getAnnotation(RequiresPermission.class);
        Permission permiso = pedido == null ? null : pedido.value();
        if (permiso == null || !administradora.actual().rol().puede(permiso)) {
            throw new DomainException(CoreError.SIN_PERMISO);
        }
    }
}
