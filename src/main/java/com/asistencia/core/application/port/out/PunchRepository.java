package com.asistencia.core.application.port.out;

import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.Punch;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface PunchRepository {

    Punch guardar(Punch marcacion);

    /** Última marcación del empleado, de cualquier día. */
    Optional<LastPunch> ultimaDe(Long empleadoId);

    /** Sin los bytes de las fotos: solo si existen. */
    List<DailyRecord> registrosEntre(Long companyId, Instant desde, Instant hasta);

    /**
     * La primera marcación de cada empleado de la empresa (empleadoId → instante). Sin fecha de ingreso en los
     * datos, es desde cuándo se le exige marcar.
     */
    Map<Long, Instant> primerasMarcaciones(Long companyId);

    /** La foto de una marcación, solo si pertenece a la empresa. */
    Optional<byte[]> fotoDe(Long marcacionId, Long companyId);
}
