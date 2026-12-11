package com.asistencia.core.application.port.in;

import com.asistencia.core.application.port.in.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.core.domain.model.Employee;

/** Perfil del empleado y su empresa según la sesión del servidor. No cuenta como actividad. */
public interface CurrentSessionUseCase {

    SessionProfile current(String tokenSesion);

    record SessionProfile(Employee empleado, CompanyBranding empresa) {
    }
}
