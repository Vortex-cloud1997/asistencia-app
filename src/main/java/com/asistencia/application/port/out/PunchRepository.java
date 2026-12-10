package com.asistencia.application.port.out;

import com.asistencia.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.domain.model.Punch;
import com.asistencia.domain.model.LastPunch;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PunchRepository {

    Punch guardar(Punch marcacion);

    /** Última marcación del empleado, de cualquier día. */
    Optional<LastPunch> ultimaDe(Long empleadoId);

    List<DailyRecord> registrosEntre(Long companyId, Instant desde, Instant hasta);
}
