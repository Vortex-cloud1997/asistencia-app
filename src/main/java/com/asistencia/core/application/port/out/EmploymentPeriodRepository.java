package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.EmploymentHistory;
import com.asistencia.core.domain.model.EmploymentPeriod;

import java.time.Instant;
import java.util.Map;

/** Los períodos laborales de cada persona. */
public interface EmploymentPeriodRepository {

    EmploymentHistory historiaDe(Long employeeId);

    /** La historia de cada persona de la empresa (quien no tiene períodos no aparece). */
    Map<Long, EmploymentHistory> historiasDeEmpresa(Long companyId);

    /**
     * Inserta un período nuevo o guarda el fin (o la reapertura) de uno existente.
     *
     * @param ahora cuándo se creó, si es nuevo
     */
    EmploymentPeriod guardar(EmploymentPeriod periodo, Instant ahora);
}
