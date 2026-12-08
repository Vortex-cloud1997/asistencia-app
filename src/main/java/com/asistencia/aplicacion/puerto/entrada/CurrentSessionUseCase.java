package com.asistencia.aplicacion.puerto.entrada;

import com.asistencia.aplicacion.puerto.entrada.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.dominio.modelo.Empleado;

/** Perfil del empleado y su empresa según la sesión del servidor. No cuenta como actividad. */
public interface CurrentSessionUseCase {

    SessionProfile current(String tokenSesion);

    record SessionProfile(Empleado empleado, CompanyBranding empresa) {
    }
}
