package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.puerto.entrada.RegistrarLatidoCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.EquipoRepositorio;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Equipo;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;

@ApplicationScoped
public class RegistrarLatidoServicio implements RegistrarLatidoCasoDeUso {

    private final EquipoRepositorio equipos;
    private final ProtectorDeSecretos secretos;
    private final Clock reloj;

    public RegistrarLatidoServicio(EquipoRepositorio equipos, ProtectorDeSecretos secretos, Clock reloj) {
        this.equipos = equipos;
        this.secretos = secretos;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void registrar(String llaveEquipo, String ip) {
        // Sin llave válida no hay latido: si no, cualquiera podría hacer pasar
        // la IP de su casa por la de la empresa.
        Equipo equipo = equipos.porHuellaLlave(secretos.huellaDeLlave(llaveEquipo))
                .orElseThrow(() -> new AsistenciaException(Motivo.EQUIPO_NO_AUTORIZADO));
        equipo.registrarLatido(ip, reloj.instant());
        equipos.guardar(equipo);
    }
}
