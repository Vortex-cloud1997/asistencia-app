package com.asistencia.core.application;

import com.asistencia.core.domain.model.EmployeeSession.Channel;

import java.time.Duration;

/**
 * @param inactividad      la sesión del celular vence si pasa este tiempo sin actividad válida
 * @param inactividadEscritorio lo mismo para la sesión de la PC (modo escritorio), mucho más corta
 * @param renovarCada      la actividad se registra como mucho una vez por este periodo
 * @param maxFallosCuenta  intentos fallidos por empresa + código dentro de la ventana
 * @param maxFallosIp      intentos fallidos por IP dentro de la ventana
 */
public record SessionRules(Duration inactividad, Duration inactividadEscritorio, Duration renovarCada,
                           int maxFallosCuenta, int maxFallosIp, Duration ventanaIntentos) {

    /** Cada canal vence a su ritmo: el celular es personal (15 días); la PC puede quedar a la vista (8 h). */
    public Duration inactividadDe(Channel canal) {
        return canal == Channel.DESK ? inactividadEscritorio : inactividad;
    }
}
