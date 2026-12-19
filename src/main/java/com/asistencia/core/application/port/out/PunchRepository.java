package com.asistencia.core.application.port.out;

import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchCorrection;
import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PunchRepository {

    Punch guardar(Punch marcacion);

    /** Última marcación válida (no anulada) del empleado, de cualquier día. */
    Optional<LastPunch> ultimaDe(Long empleadoId);

    /** Las válidas (no anuladas), en orden. Sin los bytes de las fotos: solo si existen. */
    List<DailyRecord> registrosEntre(Long companyId, Instant desde, Instant hasta);

    /** Una marcación de la empresa, válida o anulada (para corregirla). */
    Optional<PunchRef> deLaEmpresa(Long companyId, Long marcacionId);

    /** Todas las del empleado en el rango, también las anuladas, con el motivo de su corrección, en orden. */
    List<CorrectablePunch> delEmpleadoEntre(Long empleadoId, Instant desde, Instant hasta);

    /** La tacha: queda guardada, pero ya no cuenta. */
    void anular(Long marcacionId, Long correccionId);

    /** Lo justo para decidir si se puede anular. */
    record PunchRef(Long id, Long empleadoId, PunchType tipo, Instant fechaHora, boolean anulada) {
    }

    /**
     * Una marca vista para corregir.
     *
     * @param motivo         de la corrección que la creó (si es manual) o la anuló (si está anulada); null si no
     * @param autocorreccion esa corrección la hizo el mismo empleado
     */
    record CorrectablePunch(Long id, PunchType tipo, Instant fechaHora, PunchOrigin origen, boolean conFoto,
                            boolean anulada, PunchCorrection.Reason motivo, boolean autocorreccion) {
    }


    /** La foto de una marcación, solo si pertenece a la empresa. */
    Optional<byte[]> fotoDe(Long marcacionId, Long companyId);
}
