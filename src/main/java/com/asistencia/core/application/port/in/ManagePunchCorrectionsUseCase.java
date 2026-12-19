package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.PunchCorrection.Reason;
import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Corrección de marcaciones de los empleados de la empresa de la sesión: agregar una marca manual o anular una. Solo
 * la ADMIN, solo días del mes en curso, y nunca sobre sí misma si hay otra ADMIN (si es la única, queda marcada como
 * autocorrección). Cada corrección queda en la bitácora, sin la nota.
 */
public interface ManagePunchCorrectionsUseCase {

    /** Las marcas de ese día del empleado, también las anuladas, en orden. */
    List<PunchView> delDia(Long companyId, Long employeeId, LocalDate dia);

    /** La marca que faltó, a esa hora del día (en la zona horaria de la empresa). Vale como una real. */
    PunchView agregar(Long companyId, Long employeeId, LocalDate dia, LocalTime hora, PunchType tipo, Reason motivo,
                      String nota, Actor quien, String ip);

    /** La tacha: se conserva, pero deja de contar. */
    void anular(Long companyId, Long punchId, Reason motivo, String nota, Actor quien, String ip);

    /**
     * @param annulled       anulada: se ve tachada y no cuenta
     * @param reason         motivo de la corrección que la creó (manual) o la anuló; null si no
     * @param selfCorrection esa corrección la hizo el mismo empleado
     */
    record PunchView(Long id, PunchType type, Instant at, PunchOrigin origin, boolean withPhoto, boolean annulled,
                     Reason reason, boolean selfCorrection) {
    }
}
