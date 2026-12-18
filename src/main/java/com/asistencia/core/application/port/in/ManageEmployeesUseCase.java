package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.PunchMode;

import java.time.LocalDate;
import java.util.List;

/**
 * Módulo base Empleados del panel. Todas las operaciones van acotadas a la empresa de la administradora:
 * un empleado de otra empresa responde igual que uno inexistente. Cada cambio queda en la bitácora con quién lo
 * hizo ({@code quien}) y desde qué IP.
 */
public interface ManageEmployeesUseCase {

    List<EmployeeSummary> listar(Long companyId);

    /**
     * El PIN temporal solo viaja en esta respuesta; en la base queda su bcrypt.
     *
     * @param siteId su sede (activa, de la misma empresa); null = la principal
     * @param modo   cómo marca (TABLET o DESK); null = la forma por defecto de la empresa
     */
    CreatedEmployee crear(Long companyId, Long siteId, PunchMode modo, String codigo, String nombre, String cargo,
                          Actor quien, String ip);

    /** La bitácora registra que se restableció, nunca el PIN. */
    TemporaryPin restablecerPin(Long companyId, Long employeeId, Actor quien, String ip);

    void desactivar(Long companyId, Long employeeId, Actor quien, String ip);

    void reactivar(Long companyId, Long employeeId, Actor quien, String ip);

    /** Lo pasa a otra sede (activa y de la misma empresa). */
    void cambiarSede(Long companyId, Long employeeId, Long siteId, Actor quien, String ip);

    /**
     * Cambia cómo marca. DESK exige que su sede tenga ubicación. Al pasar a TABLET se cierra su sesión de la PC.
     */
    void cambiarModo(Long companyId, Long employeeId, PunchMode modo, Actor quien, String ip);

    /** Con o sin control de horario: sin él (cargos de confianza) puede marcar o no, pero nunca genera atraso. */
    void cambiarControlHorario(Long companyId, Long employeeId, Boolean controlado, Actor quien, String ip);

    /**
     * @param siteId          su sede · @param punchMode cómo marca: TABLET o DESK
     * @param remoteWorkUntil si hoy tiene teletrabajo, el último día del período; si no, null
     * @param attendanceControlled false = sin control de horario (no genera atraso)
     */
    record EmployeeSummary(Long id, String code, String name, String position, boolean active, boolean pinPending,
                           Long siteId, PunchMode punchMode, LocalDate remoteWorkUntil, boolean attendanceControlled) {
    }

    record CreatedEmployee(Long id, String code, String name, String temporaryPin) {
    }

    record TemporaryPin(String temporaryPin) {
    }
}
