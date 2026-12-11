package com.asistencia.core.application;

import java.time.Duration;

/**
 * @param inactividad      la sesión vence si pasa este tiempo sin actividad válida
 * @param renovarCada      la actividad se registra como mucho una vez por este periodo
 * @param maxFallosCuenta  intentos fallidos por empresa + código dentro de la ventana
 * @param maxFallosIp      intentos fallidos por IP dentro de la ventana
 */
public record SessionRules(Duration inactividad, Duration renovarCada,
                           int maxFallosCuenta, int maxFallosIp, Duration ventanaIntentos) {
}
