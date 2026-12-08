package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.Equipo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EquipoRepositorio {

    Optional<Equipo> porHuellaLlave(String huellaLlave);

    /** Equipos de la empresa cuyo último latido llegó después de "desde". */
    List<Equipo> conLatidoDesde(Long companyId, Instant desde);

    void guardar(Equipo equipo);
}
