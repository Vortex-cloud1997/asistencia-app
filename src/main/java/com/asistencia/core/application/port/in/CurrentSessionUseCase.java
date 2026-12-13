package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.EmployeeSession.Channel;

import com.asistencia.core.application.port.in.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.core.domain.model.Employee;

/** Perfil del empleado y su empresa según la sesión del servidor. No cuenta como actividad. */
public interface CurrentSessionUseCase {

    /** @param canal el de la cookie que la trae: una sesión de otro canal se trata como inexistente */
    SessionProfile current(String tokenSesion, Channel canal);

    record SessionProfile(Employee empleado, CompanyBranding empresa) {
    }
}
