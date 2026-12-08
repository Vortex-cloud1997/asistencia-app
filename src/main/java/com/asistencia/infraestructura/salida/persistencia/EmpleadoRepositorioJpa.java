package com.asistencia.infraestructura.salida.persistencia;

import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.dominio.modelo.Empleado;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@ApplicationScoped
public class EmpleadoRepositorioJpa implements EmpleadoRepositorio, PanacheRepository<EmpleadoEntidad> {

    @Override
    public Optional<Empleado> porCodigo(Long companyId, String codigo) {
        return find("companyId = ?1 and codigo = ?2", companyId, codigo).firstResultOptional().map(EmpleadoRepositorioJpa::aDominio);
    }

    @Override
    public Optional<Empleado> porId(Long id) {
        return findByIdOptional(id).map(EmpleadoRepositorioJpa::aDominio);
    }

    @Override
    public Optional<Empleado> porIdParaMarcar(Long id) {
        // SELECT ... FOR UPDATE
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE).map(EmpleadoRepositorioJpa::aDominio);
    }

    static Empleado aDominio(EmpleadoEntidad e) {
        return new Empleado(e.id, e.companyId, e.codigo, e.nombre, e.cargo, e.pinHash, e.activo);
    }
}
