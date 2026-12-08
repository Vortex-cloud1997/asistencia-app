package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.puerto.entrada.CerrarSesionCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.EmployeeSessionRepository;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.dominio.modelo.EmployeeSession.RevokeReason;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;

@ApplicationScoped
public class CerrarSesionServicio implements CerrarSesionCasoDeUso {

    private final EmployeeSessionRepository sesiones;
    private final ProtectorDeSecretos secretos;
    private final Clock reloj;

    public CerrarSesionServicio(EmployeeSessionRepository sesiones, ProtectorDeSecretos secretos, Clock reloj) {
        this.sesiones = sesiones;
        this.secretos = secretos;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void cerrar(String tokenSesion) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            return;
        }
        sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion)).ifPresent(sesion -> {
            sesion.revoke(reloj.instant(), RevokeReason.LOGOUT);
            sesiones.save(sesion);
        });
    }
}
