package com.asistencia.core.application.port.in;

import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.CreatedAdministrator;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.IssuedLink;

import java.util.List;

/**
 * Panel: una administradora con permiso de gestión administra a las de su propia empresa.
 * Siempre queda al menos una ADMIN activa, y nadie cambia su propio rol ni se da de baja.
 */
public interface CompanyAdministratorsUseCase {

    List<AdministratorSummary> listar(Long companyId);

    /** @param rol ADMIN, SUPPORT o READER */
    CreatedAdministrator crear(Long companyId, String nombre, String correo, String rol);

    void cambiarRol(Long companyId, Long actorId, Long administratorId, String rol);

    void desactivar(Long companyId, Long actorId, Long administratorId);

    /** Activación si aún no tiene contraseña; restablecimiento si ya la tiene. */
    IssuedLink nuevoEnlace(Long companyId, Long administratorId);

    /** @param activated false mientras no defina su contraseña con el enlace */
    record AdministratorSummary(Long id, String name, String email, String role, boolean active, boolean activated) {
    }
}
