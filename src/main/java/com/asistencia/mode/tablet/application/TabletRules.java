package com.asistencia.mode.tablet.application;

import java.time.Duration;

/**
 * Reglas propias del modo tablet. Se leen de las mismas propiedades de siempre
 * ({@code asistencia.validar-red}, {@code asistencia.ventana-latido}, {@code asistencia.renovacion-fuera-de-red}).
 *
 * @param validarRed           false desactiva la comparación de IPs (modo demo)
 * @param ventanaLatido        un latido más antiguo que esto ya no sirve como referencia de la red
 * @param renovacionFueraDeRed cada cuánto revisa de nuevo el celular cuando está fuera de la red
 */
public record TabletRules(boolean validarRed, Duration ventanaLatido, Duration renovacionFueraDeRed) {
}
