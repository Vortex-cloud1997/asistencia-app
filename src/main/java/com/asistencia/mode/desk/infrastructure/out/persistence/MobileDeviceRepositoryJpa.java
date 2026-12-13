package com.asistencia.mode.desk.infrastructure.out.persistence;

import com.asistencia.mode.desk.application.port.out.MobileDeviceRepository;
import com.asistencia.mode.desk.domain.model.MobileDevice;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class MobileDeviceRepositoryJpa implements MobileDeviceRepository, PanacheRepository<MobileDeviceEntity> {

    @Override
    public Optional<MobileDevice> activeFor(Long employeeId) {
        return find("employeeId = ?1 and revokedAt is null", employeeId).firstResultOptional()
                .map(MobileDeviceRepositoryJpa::toDomain);
    }

    @Override
    public List<MobileDevice> activeOfCompany(Long companyId) {
        return find("companyId = ?1 and revokedAt is null", Sort.by("employeeId"), companyId).stream()
                .map(MobileDeviceRepositoryJpa::toDomain)
                .toList();
    }

    @Override
    public void save(MobileDevice device) {
        MobileDeviceEntity entity = new MobileDeviceEntity();
        entity.companyId = device.companyId();
        entity.employeeId = device.employeeId();
        entity.secretHash = device.secretHash();
        entity.registeredAt = device.registeredAt();
        entity.revokedAt = device.revokedAt();
        persist(entity);
    }

    @Override
    public boolean revokeActive(Long employeeId, Instant now) {
        return update("revokedAt = ?1 where employeeId = ?2 and revokedAt is null", now, employeeId) > 0;
    }

    private static MobileDevice toDomain(MobileDeviceEntity e) {
        return new MobileDevice(e.id, e.companyId, e.employeeId, e.secretHash, e.registeredAt, e.revokedAt);
    }
}
