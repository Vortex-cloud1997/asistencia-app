/** Problemas de la ubicación, con el texto que ve el empleado. */
export const PROBLEMAS_UBICACION = {
  DENEGADA: 'No diste permiso para usar tu ubicación: la marcación queda «fuera de zona». Actívalo en los ajustes del navegador.',
  SIN_SENAL: 'No se pudo obtener tu ubicación a tiempo: la marcación queda «fuera de zona».',
  NO_SOPORTADA: 'Este navegador no da la ubicación: la marcación queda «fuera de zona».',
};

const RELOJ = { despues: (f, ms) => setTimeout(f, ms), cancelar: (id) => clearTimeout(id) };

/**
 * Escucha la ubicación y se queda con la lectura más precisa. Dentro de un edificio la primera suele ser
 * gruesa (Wi-Fi o antena, ± decenas de metros) y las siguientes mejoran: por eso se empieza a escuchar
 * al tocar «Marcar» y se aprovecha el tiempo del escaneo y de la foto.
 *
 * @param suficienteM con una lectura así de precisa deja de escuchar
 * @param limiteMs    pasado este tiempo deja de escuchar, haya o no lectura
 * @returns { mejor(esperaMs), detener() }. mejor() nunca falla: da { latitud, longitud, precisionM } o { problema }
 */
export function seguirUbicacion(geo = globalThis.navigator?.geolocation,
  { suficienteM = 30, limiteMs = 12_000, reloj = RELOJ } = {}) {
  let mejor = null;
  let problema = geo ? null : 'NO_SOPORTADA';
  let terminado = !geo;
  let id = null;
  let limite = null;
  const interesados = new Set();
  const avisar = () => [...interesados].forEach((revisar) => revisar());

  const detener = () => {
    if (id !== null) geo.clearWatch(id);
    id = null;
    reloj.cancelar(limite);
    terminado = true;
    avisar();
  };

  if (geo) {
    id = geo.watchPosition(({ coords }) => {
      const lectura = { latitud: coords.latitude, longitud: coords.longitude, precisionM: Math.round(coords.accuracy) };
      if (!mejor || lectura.precisionM < mejor.precisionM) mejor = lectura;
      if (mejor.precisionM <= suficienteM) detener();
      else avisar();
    }, (error) => {
      if (error.code === 1) {   // PERMISSION_DENIED: no va a cambiar
        problema = 'DENEGADA';
        detener();
      }   // sin señal por ahora: sigue escuchando hasta el límite
    }, { enableHighAccuracy: true, maximumAge: 0, timeout: limiteMs });
    limite = reloj.despues(detener, limiteMs);
  }

  /**
   * Espera hasta esperaMs una lectura suficiente; si no llega, da la mejor que haya. Si todavía no hay
   * ninguna, espera la primera (o el límite).
   */
  const mejorLectura = (esperaMs = 3_000) => new Promise((resolver) => {
    let vencio = false;
    let plazo = null;
    const revisar = () => {
      const lista = terminado || (mejor && mejor.precisionM <= suficienteM) || (vencio && mejor);
      if (!lista) return;
      interesados.delete(revisar);
      reloj.cancelar(plazo);
      resolver(mejor ?? { problema: problema ?? 'SIN_SENAL' });
    };
    interesados.add(revisar);
    plazo = reloj.despues(() => { vencio = true; revisar(); }, esperaMs);
    revisar();
  });

  return { mejor: mejorLectura, detener };
}
