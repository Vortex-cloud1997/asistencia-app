package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.domain.model.Employee;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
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

    @Override
    public List<Employee> deEmpresa(Long companyId) {
        return list("companyId = ?1 order by codigo", companyId).stream().map(EmployeeRepositoryJpa::aDominio).toList();
    }

    @Override
    public long activosEnSede(Long siteId) {
        return count("siteId = ?1 and activo = true", siteId);
    }

    @Override
    public Employee guardar(Employee empleado) {
        if (empleado.id() == null) {
            EmployeeEntity entidad = new EmployeeEntity();
            entidad.companyId = empleado.companyId();
            entidad.siteId = empleado.siteId();
            entidad.punchMode = empleado.modo();
            entidad.codigo = empleado.codigo();
            entidad.nombre = empleado.nombre();
            entidad.cargo = empleado.cargo();
            entidad.pinHash = empleado.pinHash();
            entidad.activo = empleado.activo();
            entidad.pinTemporal = empleado.pinTemporal();
            entidad.controlHorario = empleado.controlHorario();
            persist(entidad);
            return aDominio(entidad);
        }
        EmployeeEntity entidad = findById(empleado.id());
        entidad.siteId = empleado.siteId();
        entidad.punchMode = empleado.modo();
        entidad.pinHash = empleado.pinHash();
        entidad.activo = empleado.activo();
        entidad.pinTemporal = empleado.pinTemporal();
        entidad.controlHorario = empleado.controlHorario();
        return aDominio(entidad);
    }

    static Employee aDominio(EmployeeEntity e) {
        return new Employee(e.id, e.companyId, e.siteId, e.punchMode, e.codigo, e.nombre, e.cargo, e.pinHash, e.activo,
                e.pinTemporal, e.controlHorario);
    }
}
