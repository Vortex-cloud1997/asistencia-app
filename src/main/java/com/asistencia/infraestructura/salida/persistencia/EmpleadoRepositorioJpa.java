package com.asistencia.infraestructura.salida.persistencia;

import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.dominio.modelo.Empleado;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;

/** Adaptador de salida: implementa el puerto del dominio usando Panache sobre PostgreSQL. */
@ApplicationScoped
public class EmpleadoRepositorioJpa implements EmpleadoRepositorio, PanacheRepository<EmpleadoEntidad> {

    @Override
    public Optional<Empleado> porCodigo(String codigo) {
        return find("codigo", codigo).firstResultOptional().map(EmpleadoRepositorioJpa::aDominio);
    }

    @Override
    public Optional<Empleado> porId(Long id) {
        return findByIdOptional(id).map(EmpleadoRepositorioJpa::aDominio);
    }

    @Override
    public Optional<Empleado> porIdParaMarcar(Long id) {
        // SELECT ... FOR UPDATE: otra marcación del mismo empleado espera hasta el commit/rollback
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE).map(EmpleadoRepositorioJpa::aDominio);
    }

    static Empleado aDominio(EmpleadoEntidad e) {
        return new Empleado(e.id, e.codigo, e.nombre, e.cargo, e.pinHash, e.activo);
    }
}
