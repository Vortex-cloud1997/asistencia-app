package com.asistencia.infrastructure.out.persistence;

import com.asistencia.application.port.out.EmployeeRepository;
import com.asistencia.domain.model.Employee;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@ApplicationScoped
public class EmployeeRepositoryJpa implements EmployeeRepository, PanacheRepository<EmployeeEntity> {

    @Override
    public Optional<Employee> porCodigo(Long companyId, String codigo) {
        return find("companyId = ?1 and codigo = ?2", companyId, codigo).firstResultOptional().map(EmployeeRepositoryJpa::aDominio);
    }

    @Override
    public Optional<Employee> porId(Long id) {
        return findByIdOptional(id).map(EmployeeRepositoryJpa::aDominio);
    }

    @Override
    public Optional<Employee> porIdParaMarcar(Long id) {
        // SELECT ... FOR UPDATE
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE).map(EmployeeRepositoryJpa::aDominio);
    }

    static Employee aDominio(EmployeeEntity e) {
        return new Employee(e.id, e.companyId, e.codigo, e.nombre, e.cargo, e.pinHash, e.activo);
    }
}
