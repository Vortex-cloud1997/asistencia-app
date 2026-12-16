package com.asistencia.core.application;

import com.asistencia.core.domain.model.CompanyRules;

/**
 * Las reglas del despliegue ({@code asistencia.intervalo-minimo-marcacion}, {@code asistencia.duracion-maxima-jornada},
 * {@code asistencia.ubicacion.fuera-de-zona}, {@code asistencia.validar-red}): las usa cada empresa mientras su ADMIN
 * no guarde las suyas.
 */
public record CompanyRulesDefaults(CompanyRules reglas) {
}
