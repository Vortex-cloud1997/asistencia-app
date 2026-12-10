package com.asistencia.application.port.in;

import com.asistencia.domain.model.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface DailyReportUseCase {

    /** La empresa la decide la sesión de la administradora, nunca un parámetro del cliente. */
    List<DailyRecord> consultar(Long companyId, LocalDate fecha);

    /** Para agrupar por persona usar {@code empleadoId}: el nombre puede repetirse. */
    record DailyRecord(Long marcacionId, Long empleadoId, String nombre, String iniciales,
                       PunchType tipo, Instant fechaHora) {
    }
}
