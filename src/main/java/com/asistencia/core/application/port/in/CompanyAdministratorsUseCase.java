package com.asistencia.core.application.port.in;

import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.CreatedAdministrator;
import com.asistencia.core.application.port.in.ManageAdministratorsUseCase.IssuedLink;
import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.util.List;

/**
 * Panel: una administradora con permiso de gestión administra a las de su propia empresa.
 * Siempre queda al menos una ADMIN activa, y nadie cambia su propio rol ni se da de baja.
 */
public interface CompanyAdministratorsUseCase {

    List<AdministratorSummary> listar(Long companyId);

    /** @param rol ADMIN, SUPPORT o READER */
    CreatedAdministrator crear(Long companyId, String nombre, String correo, String rol, Actor quien, String ip);

    /** {@code quien} no puede cambiar su propio rol. */
    void cambiarRol(Long companyId, Long administratorId, String rol, Actor quien, String ip);

    /** {@code quien} no puede darse de baja. */
    void desactivar(Long companyId, Long administratorId, Actor quien, String ip);

    /** Activación si aún no tiene contraseña; restablecimiento si ya la tiene. La bitácora nunca guarda el enlace. */
    IssuedLink nuevoEnlace(Long companyId, Long administratorId, Actor quien, String ip);

    /**
     * Indica qué empleado es esta misma persona (la contadora que también marca), o lo quita con null. Decide la
     * regla de autocorrección de marcaciones. Queda en la bitácora.
     */
    void vincularEmpleado(Long companyId, Long administratorId, Long employeeId, Actor quien, String ip);

    /**
     * @param activated  false mientras no defina su contraseña con el enlace
     * @param employeeId el empleado que es esta misma persona, o null
     */
    record AdministratorSummary(Long id, String name, String email, String role, boolean active, boolean activated,
                                Long employeeId) {
    }
}
