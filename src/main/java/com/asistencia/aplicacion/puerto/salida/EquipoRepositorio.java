package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.Equipo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EquipoRepositorio {

    Optional<Equipo> porHuellaLlave(String huellaLlave);

    Optional<Equipo> porId(Long id);

    /** Todos los equipos de la empresa, activos o no, en orden de registro. */
    List<Equipo> deEmpresa(Long companyId);

    /** Equipos ACTIVOS de la empresa cuyo último latido llegó después de "desde". */
    List<Equipo> conLatidoDesde(Long companyId, Instant desde);

    /** Inserta si no tiene id; si lo tiene, actualiza latido y estado. Devuelve el equipo con su id. */
    Equipo guardar(Equipo equipo);
}
