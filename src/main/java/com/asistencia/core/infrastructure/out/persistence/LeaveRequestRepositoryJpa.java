package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.LeaveRequestRepository;
import com.asistencia.core.domain.model.LeaveRequest.LeaveStatus;
import com.asistencia.core.domain.model.LeaveRequest;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class LeaveRequestRepositoryJpa implements LeaveRequestRepository, PanacheRepository<LeaveRequestEntity> {

    @Override
    public List<LeaveRequest> delEmpleadoDesde(Long employeeId, LocalDate desde) {
        return list("employeeId = ?1 and hasta >= ?2 order by desde, id", employeeId, desde).stream()
                .map(LeaveRequestRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public List<LeaveRequest> aprobadosEntre(Long companyId, LocalDate desde, LocalDate hasta) {
        return list("companyId = ?1 and estado = ?2 and desde <= ?4 and hasta >= ?3 order by desde",
                companyId, LeaveStatus.APROBADO, desde, hasta).stream()
                .map(LeaveRequestRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public Optional<LeaveRequest> deLaEmpresa(Long companyId, Long leaveId) {
        return find("id = ?1 and companyId = ?2", leaveId, companyId).firstResultOptional()
                .map(LeaveRequestRepositoryJpa::aDominio);
    }

    @Override
    public LeaveRequest guardar(LeaveRequest p) {
        LeaveRequestEntity e = p.id() == null ? new LeaveRequestEntity() : findById(p.id());
        e.companyId = p.companyId();
        e.employeeId = p.employeeId();
        e.tipo = p.tipo();
        e.desde = p.desde();
        e.hasta = p.hasta();
        e.estado = p.estado();
        e.origen = p.origen();
        e.registradoPor = p.registradoPor();
        e.aprobadoPor = p.aprobadoPor();
        e.aprobadoEn = p.aprobadoEn();
        e.anuladoPor = p.anuladoPor();
        e.anuladoEn = p.anuladoEn();
        e.observacion = p.observacion();
        e.creadoEn = p.creadoEn();
        if (p.id() == null) {
            persist(e);
        }
        return aDominio(e);
    }

    private static LeaveRequest aDominio(LeaveRequestEntity e) {
        return new LeaveRequest(e.id, e.companyId, e.employeeId, e.tipo, e.desde, e.hasta, e.estado, e.origen,
                e.registradoPor, e.aprobadoPor, e.aprobadoEn, e.anuladoPor, e.anuladoEn, e.observacion, e.creadoEn);
    }
}
