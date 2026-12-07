package com.asistencia.aplicacion.puerto.entrada;

import com.asistencia.dominio.modelo.TipoMarcacion;

import java.time.Instant;
import java.util.UUID;

public interface ValidarMarcacionCasoDeUso {

    ResultadoMarcacion validar(SolicitudMarcacion solicitud);

    record SolicitudMarcacion(UUID token, String llaveEquipo, String ipEquipo, byte[] foto) {
    }

    record ResultadoMarcacion(String nombre, String iniciales, String cargo,
                              TipoMarcacion tipo, Instant fechaHora) {
    }
}
