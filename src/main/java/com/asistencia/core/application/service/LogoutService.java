package com.asistencia.core.application.service;

import com.asistencia.core.application.port.in.LogoutUseCase;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.model.EmployeeSession.RevokeReason;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;

@ApplicationScoped
public class LogoutService implements LogoutUseCase {

    private final EmployeeSessionRepository sesiones;
    private final SecretProtector secretos;
    private final Clock reloj;

    public LogoutService(EmployeeSessionRepository sesiones, SecretProtector secretos, Clock reloj) {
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
