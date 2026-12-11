package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface DailyReportUseCase {

    /** La empresa la decide la sesión de la administradora, nunca un parámetro del cliente. */
    List<DailyRecord> consultar(Long companyId, LocalDate fecha);

    /**
     * Para agrupar por persona usar {@code empleadoId}: el nombre puede repetirse.
     * La foto no viaja aquí: {@code conFoto} indica si se puede pedir aparte por {@code marcacionId}.
     */
    record DailyRecord(Long marcacionId, Long empleadoId, String nombre, String iniciales,
                       PunchType tipo, Instant fechaHora, boolean conFoto) {
    }
}
