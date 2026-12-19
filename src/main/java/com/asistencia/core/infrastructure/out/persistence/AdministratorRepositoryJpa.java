package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.AdministratorRepository;
import com.asistencia.core.domain.model.Administrator.Role;
import com.asistencia.core.domain.model.Administrator;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class AdministratorRepositoryJpa implements AdministratorRepository, PanacheRepository<AdministratorEntity> {

    @Override
    public Optional<Administrator> porCorreo(String correo) {
        return find("email", correo).firstResultOptional().map(AdministratorRepositoryJpa::aDominio);
    }

    @Override
    public Optional<Administrator> porId(Long id) {
        return findByIdOptional(id).map(AdministratorRepositoryJpa::aDominio);
    }

    @Override
    public List<Administrator> deEmpresa(Long companyId) {
        return find("companyId", Sort.by("name"), companyId).stream()
                .map(AdministratorRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public List<Administrator> adminsActivasParaCambiar(Long companyId) {
        // SELECT ... FOR UPDATE
        return find("companyId = ?1 and role = ?2 and active = true", companyId, Role.ADMIN)
                .withLock(LockModeType.PESSIMISTIC_WRITE)
                .stream()
                .map(AdministratorRepositoryJpa::aDominio)
                .toList();
    }

    @Override
    public Administrator guardar(Administrator a) {
        if (a.id() == null) {
            AdministratorEntity entidad = new AdministratorEntity();
            entidad.companyId = a.companyId();
            entidad.name = a.nombre();
            entidad.email = a.correo();
            entidad.passwordHash = a.hashContrasena();
            entidad.role = a.rol();
            entidad.active = a.activa();
            entidad.createdAt = a.creadaEn();
            entidad.employeeId = a.employeeId();
            persist(entidad);
            return aDominio(entidad);
        }
        // Empresa, nombre y correo no cambian después del alta
        AdministratorEntity entidad = findById(a.id());
        entidad.passwordHash = a.hashContrasena();
        entidad.role = a.rol();
        entidad.active = a.activa();
        entidad.employeeId = a.employeeId();
        return aDominio(entidad);
    }

    private static Administrator aDominio(AdministratorEntity e) {
        return new Administrator(e.id, e.companyId, e.name, e.email, e.passwordHash, e.role, e.active, e.createdAt,
                e.employeeId);
    }
}
