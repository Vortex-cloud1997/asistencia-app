/** Problemas de la ubicación, con el texto que ve el empleado. */
export const PROBLEMAS_UBICACION = {
  DENEGADA: 'No diste permiso para usar tu ubicación: la marcación queda «fuera de zona». Actívalo en los ajustes del navegador.',
  SIN_SENAL: 'No se pudo obtener tu ubicación a tiempo: la marcación queda «fuera de zona».',
  NO_SOPORTADA: 'Este navegador no da la ubicación: la marcación queda «fuera de zona».',
};

/**
 * Lee la ubicación una vez, con alta precisión. Nunca falla: si no se puede, responde el problema.
 *
 * @returns {Promise<{latitud: number, longitud: number, precisionM: number} | {problema: string}>}
 */
export function leerUbicacion(geo = globalThis.navigator?.geolocation, esperaMs = 10_000) {
  if (!geo) {
    return Promise.resolve({ problema: 'NO_SOPORTADA' });
  }
  return new Promise((resolver) => {
    geo.getCurrentPosition(
      ({ coords }) => resolver({
        latitud: coords.latitude,
        longitud: coords.longitude,
        precisionM: Math.round(coords.accuracy),
      }),
      (error) => resolver({ problema: error.code === 1 ? 'DENEGADA' : 'SIN_SENAL' }),   // 1 = PERMISSION_DENIED
      { enableHighAccuracy: true, timeout: esperaMs, maximumAge: 0 },
    );
  });
}
