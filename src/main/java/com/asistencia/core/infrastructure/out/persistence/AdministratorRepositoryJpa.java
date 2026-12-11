package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.AdministratorRepository;
import com.asistencia.core.domain.model.Administrator;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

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
            persist(entidad);
            return aDominio(entidad);
        }
        // Empresa, nombre, correo y rol no cambian después del alta
        AdministratorEntity entidad = findById(a.id());
        entidad.passwordHash = a.hashContrasena();
        entidad.active = a.activa();
        return aDominio(entidad);
    }

    private static Administrator aDominio(AdministratorEntity e) {
        return new Administrator(e.id, e.companyId, e.name, e.email, e.passwordHash, e.role, e.active, e.createdAt);
    }
}
