package com.asistencia.mode.tablet.application;

import java.time.Duration;

/**
 * Reglas técnicas del modo tablet ({@code asistencia.ventana-latido}, {@code asistencia.renovacion-fuera-de-red}).
 * Si se valida la red lo decide cada empresa: {@code CompanyRules.validarRed()}.
 *
 * @param ventanaLatido        un latido más antiguo que esto ya no sirve como referencia de la red
 * @param renovacionFueraDeRed cada cuánto revisa de nuevo el celular cuando está fuera de la red
 */
public record TabletRules(Duration ventanaLatido, Duration renovacionFueraDeRed) {
}
