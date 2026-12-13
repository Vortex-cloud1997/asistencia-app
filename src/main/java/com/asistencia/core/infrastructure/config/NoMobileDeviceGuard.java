package com.asistencia.core.infrastructure.config;

import com.asistencia.core.application.port.out.MobileDeviceGuard;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.Employee;
import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Optional;

/** Por defecto el celular no se registra. {@code @DefaultBean}: si un modo trae su propia implementación, gana esa. */
@DefaultBean
@ApplicationScoped
public class NoMobileDeviceGuard implements MobileDeviceGuard {

    @Override
    public Optional<String> alIngresar(Company empresa, Employee empleado, String secretoDelCelular, Instant ahora) {
        return Optional.empty();
    }
}
