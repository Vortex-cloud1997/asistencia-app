package com.asistencia.application.service;

import com.asistencia.application.AttendanceRules;
import com.asistencia.application.port.in.DailyReportUseCase;
import com.asistencia.application.port.out.CompanyRepository;
import com.asistencia.application.port.out.PunchRepository;
import com.asistencia.domain.exception.AttendanceException;
import com.asistencia.domain.exception.AttendanceException.Reason;
import com.asistencia.domain.model.Company;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;

@ApplicationScoped
public class DailyReportService implements DailyReportUseCase {

    private final CompanyRepository companies;
    private final PunchRepository marcaciones;
    private final AttendanceRules reglas;

    public DailyReportService(CompanyRepository companies, PunchRepository marcaciones,
                                AttendanceRules reglas) {
        this.companies = companies;
        this.marcaciones = marcaciones;
        this.reglas = reglas;
    }

    @Override
    public List<DailyRecord> consultar(String empresa, LocalDate fecha) {
        // Sin autenticación de supervisor, el reporte abierto solo se permite con una única empresa activa.
        if (companies.countActive() != 1) {
            throw new AttendanceException(Reason.SUPERVISOR_REQUERIDO);
        }
        Company company = companies.byCode(empresa)
                .filter(Company::active)
                .orElseThrow(() -> new AttendanceException(Reason.EMPRESA_NO_ENCONTRADA));
        return marcaciones.registrosEntre(company.id(), reglas.inicioDe(fecha), reglas.finDe(fecha));
    }
}
