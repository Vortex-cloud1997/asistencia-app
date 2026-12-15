package com.asistencia.core.domain.service;

import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.model.PunchLocation;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Ubica una lectura del GPS entre las sedes de la empresa:
 * <ol>
 *   <li>dentro del radio de <b>su</b> sede → su sede;</li>
 *   <li>si no, dentro del radio de <b>otra</b> sede → «otra sede» (se registra igual);</li>
 *   <li>si no, fuera de zona (la distancia, a su sede o, si no tiene ubicación, a la más cercana).</li>
 * </ol>
 * Solo cuentan las sedes activas con ubicación. Sin coordenadas, fuera de zona.
 */
public final class SiteLocator {

    /**
     * @param siteId    la sede donde quedó (null si fue fuera de zona)
     * @param otraSede  true si quedó en una sede que no es la del empleado
     * @param ubicacion la lectura con su distancia (a la sede donde quedó, o a la de referencia si fue fuera)
     */
    public record Placement(Long siteId, String sede, boolean otraSede, PunchLocation ubicacion) {
    }

    private SiteLocator() {
    }

    public static Placement ubicar(List<OfficeSite> sedes, Long sedeDelEmpleado, Double lat, Double lng,
                                   Integer precisionM) {
        List<OfficeSite> conUbicacion = sedes.stream().filter(OfficeSite::activa).filter(OfficeSite::tieneUbicacion).toList();
        if (lat == null || lng == null || conUbicacion.isEmpty()) {
            PunchLocation sinReferencia = lat == null || lng == null
                    ? PunchLocation.desconocida()
                    : new PunchLocation(lat, lng, precisionM, null, true);
            if (lat != null && lng != null) {
                validar(lat, lng, precisionM);
            }
            return new Placement(null, null, false, sinReferencia);
        }
        Optional<OfficeSite> suya = conUbicacion.stream().filter(s -> Objects.equals(s.id(), sedeDelEmpleado)).findFirst();
        if (suya.isPresent()) {
            PunchLocation enSuya = suya.get().ubicacion().ubicar(lat, lng, precisionM);   // valida los rangos
            if (!enSuya.fueraDeZona()) {
                return new Placement(suya.get().id(), suya.get().nombre(), false, enSuya);
            }
        }
        Optional<OfficeSite> otra = conUbicacion.stream()
                .filter(s -> !Objects.equals(s.id(), sedeDelEmpleado))
                .filter(s -> !s.ubicacion().ubicar(lat, lng, precisionM).fueraDeZona())
                .min(Comparator.comparingInt(s -> s.ubicacion().distanciaA(lat, lng)));
        if (otra.isPresent()) {
            return new Placement(otra.get().id(), otra.get().nombre(), true, otra.get().ubicacion().ubicar(lat, lng, precisionM));
        }
        OfficeSite referencia = suya.orElseGet(() -> conUbicacion.stream()
                .min(Comparator.comparingInt(s -> s.ubicacion().distanciaA(lat, lng))).orElseThrow());
        return new Placement(null, null, false, referencia.ubicacion().ubicar(lat, lng, precisionM));
    }

    private static void validar(double lat, double lng, Integer precisionM) {
        // La misma validación de rangos que OfficeLocation, con una ubicación cualquiera
        new OfficeLocation(0, 0, 1).ubicar(lat, lng, precisionM);
    }
}
