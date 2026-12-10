package com.asistencia.application.service;

import com.asistencia.application.AttendanceRules;
import com.asistencia.application.port.in.DailyReportUseCase;
import com.asistencia.application.port.out.PunchRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;

@ApplicationScoped
public class DailyReportService implements DailyReportUseCase {

    private final PunchRepository marcaciones;
    private final AttendanceRules reglas;

    public DailyReportService(PunchRepository marcaciones, AttendanceRules reglas) {
        this.marcaciones = marcaciones;
        this.reglas = reglas;
    }

    @Override
    public List<DailyRecord> consultar(Long companyId, LocalDate fecha) {
        return marcaciones.registrosEntre(companyId, reglas.inicioDe(fecha), reglas.finDe(fecha));
    }
}
