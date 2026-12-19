package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.RawPunchesUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.PunchRepository.RawFilter;
import com.asistencia.core.application.port.out.PunchRepository.RawPunch;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@ApplicationScoped
public class RawPunchesService implements RawPunchesUseCase {

    private final PunchRepository marcaciones;
    private final EmployeeRepository empleados;
    private final OfficeSiteRepository sedes;
    private final AttendanceRules reglas;

    public RawPunchesService(PunchRepository marcaciones, EmployeeRepository empleados, OfficeSiteRepository sedes,
                             AttendanceRules reglas) {
        this.marcaciones = marcaciones;
        this.empleados = empleados;
        this.sedes = sedes;
        this.reglas = reglas;
    }

    @Override
    public List<RawPunchView> entre(Long companyId, RawPunchQuery c) {
        LocalDate desde = c.from();
        LocalDate hasta = c.to();
        if (desde == null || hasta == null || hasta.isBefore(desde)
                || ChronoUnit.DAYS.between(desde, hasta) + 1 > DIAS_MAXIMOS) {
            throw new DomainException(CoreError.MARCACIONES_RANGO_NO_VALIDO);
        }
        // Un filtro de otra empresa no se responde con «vacío»: se dice que no existe
        if (c.employeeId() != null && empleados.porId(c.employeeId())
                .filter(e -> e.companyId().equals(companyId)).isEmpty()) {
            throw new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO);
        }
        if (c.siteId() != null && sedes.deLaEmpresa(companyId, c.siteId()).isEmpty()) {
            throw new DomainException(CoreError.SEDE_NO_ENCONTRADA);
        }
        return marcaciones.crudasEntre(companyId, reglas.inicioDe(desde), reglas.finDe(hasta),
                        new RawFilter(c.employeeId(), c.siteId(), c.includeAnnulled())).stream()
                .map(RawPunchesService::vista)
                .toList();
    }

    private static RawPunchView vista(RawPunch m) {
        return new RawPunchView(m.id(), m.empleadoId(), m.codigo(), m.nombre(), m.tipo(), m.fechaHora(), m.origen(),
                m.sede(), m.otraSede(), m.teletrabajo(), m.fueraDeZona(), m.conFoto(), m.anulada(), m.motivo(),
                m.autocorreccion(), m.datosBorrados());
    }
}
