package com.asistencia.core.application.port.in;

import java.util.List;

/**
 * Módulo base Empleados del panel. Todas las operaciones van acotadas a la empresa de la administradora:
 * un empleado de otra empresa responde igual que uno inexistente.
 */
public interface ManageEmployeesUseCase {

    List<EmployeeSummary> listar(Long companyId);

    /**
     * El PIN temporal solo viaja en esta respuesta; en la base queda su bcrypt.
     *
     * @param siteId su sede (activa, de la misma empresa); null = la principal
     */
    CreatedEmployee crear(Long companyId, Long siteId, String codigo, String nombre, String cargo);

    TemporaryPin restablecerPin(Long companyId, Long employeeId);

    void desactivar(Long companyId, Long employeeId);

    void reactivar(Long companyId, Long employeeId);

    /** Lo pasa a otra sede (activa y de la misma empresa). */
    void cambiarSede(Long companyId, Long employeeId, Long siteId);

    /** @param siteId su sede */
    record EmployeeSummary(Long id, String code, String name, String position, boolean active, boolean pinPending,
                           Long siteId) {
    }

    record CreatedEmployee(Long id, String code, String name, String temporaryPin) {
    }

    record TemporaryPin(String temporaryPin) {
    }
}
