package com.asistencia.core.application.port.in;

import com.asistencia.core.application.port.in.ManageEmployeesUseCase.EmploymentPeriodView;
import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.time.LocalDate;
import java.util.List;

/**
 * Corregir las fechas de un período laboral: un error al escribir el ingreso o la baja. Las novedades de nómina de
 * esos días se recalculan (igual que al agregar un feriado hacia atrás).
 */
public interface CorrectEmploymentPeriodUseCase {

    /**
     * @param hasta null si es el período abierto (sigue trabajando); para cerrarlo está la baja
     * @return su historial laboral ya corregido
     */
    List<EmploymentPeriodView> corregir(Long companyId, Long employeeId, Long periodId, LocalDate desde,
                                        LocalDate hasta, Actor quien, String ip);
}
