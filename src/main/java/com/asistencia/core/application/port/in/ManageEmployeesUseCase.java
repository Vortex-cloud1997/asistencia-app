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
    /** @param fechaIngreso su primer día; null = hoy (puede ser de hasta un año atrás o 60 días adelante) */
    CreatedEmployee crear(Long companyId, Long siteId, PunchMode modo, String codigo, String nombre, String cargo,
                          LocalDate fechaIngreso, Actor quien, String ip);

    /** La bitácora registra que se restableció, nunca el PIN. */
    TemporaryPin restablecerPin(Long companyId, Long employeeId, Actor quien, String ip);

    /** @param fechaBaja su último día de trabajo; null = hoy. No puede ser futura. */
    void desactivar(Long companyId, Long employeeId, LocalDate fechaBaja, Actor quien, String ip);

    /**
     * Reingreso: abre un período nuevo desde esa fecha (null = hoy) o, si vuelve sin hueco tras su baja, reabre el
     * mismo (una baja por error se corrige así).
     */
    void reactivar(Long companyId, Long employeeId, LocalDate fechaReingreso, Actor quien, String ip);

    /** Sus períodos laborales, del más antiguo al más reciente. */
    List<EmploymentPeriodView> historialLaboral(Long companyId, Long employeeId);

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
     * @param employedSince        el inicio de su período actual (o del último, si está de baja)
     * @param leftOn               si está de baja, su último día; si no, null
     */
    record EmployeeSummary(Long id, String code, String name, String position, boolean active, boolean pinPending,
                           Long siteId, PunchMode punchMode, LocalDate remoteWorkUntil, boolean attendanceControlled,
                           LocalDate employedSince, LocalDate leftOn) {
    }

    /**
     * @param id para corregir sus fechas
     * @param to null mientras siga trabajando
     */
    record EmploymentPeriodView(Long id, LocalDate from, LocalDate to) {
    }

    record CreatedEmployee(Long id, String code, String name, String temporaryPin) {
    }

    record TemporaryPin(String temporaryPin) {
    }
}
