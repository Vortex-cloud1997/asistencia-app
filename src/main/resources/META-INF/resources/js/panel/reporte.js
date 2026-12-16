import { hora, minutosDelDia } from '../shared/tiempo.js';

// TODO: horario desde el backend (por empresa)
export const HORA_ENTRADA = 8 * 60;   // 08:00, en minutos
export const TOLERANCIA_MIN = 5;
export const SUBTITULO = `Horario de entrada 08:00 · tolerancia ${TOLERANCIA_MIN} min`;

/**
 * Una fila por empleado (por id: los nombres pueden repetirse), con primera entrada y última salida.
 * Los registros ya vienen ordenados por hora.
 */
export function resumir(registros) {
  const porPersona = new Map();
  for (const r of registros) {
    const fila = porPersona.get(r.empleadoId)
      ?? { empleadoId: r.empleadoId, nombre: r.nombre, iniciales: r.iniciales, entrada: null, salida: null,
        fotoEntrada: null, fotoSalida: null, lugarEntrada: null, lugarSalida: null };
    if (r.tipo === 'ENTRADA' && !fila.entrada) {
      fila.entrada = r.fechaHora;
      fila.fotoEntrada = r.conFoto ? r.marcacionId : null;
      fila.lugarEntrada = lugar(r);
    }
    if (r.tipo === 'SALIDA') {
      fila.salida = r.fechaHora;
      fila.fotoSalida = r.conFoto ? r.marcacionId : null;
      fila.lugarSalida = lugar(r);
    }
    porPersona.set(r.empleadoId, fila);
  }
  return [...porPersona.values()].map((fila) => ({ ...fila, atraso: minutosDeAtraso(fila.entrada) }));
}

/**
 * Desde dónde se marcó, listo para mostrar.
 * { origen: 'Tablet' | 'Celular', distancia: '55 m' | null, precision: '±18 m' | null,
 *   fueraDeZona: boolean, mapa: url de OpenStreetMap | null, sede: nombre | null, otraSede: boolean,
 *   teletrabajo: boolean }
 * Origen: TABLET «Tablet» · DESK «Celular» (escaneó el QR de su PC) · REMOTE «App, sin QR» (teletrabajo con tablet).
 */
export function lugar({ origen, ubicacion, sede = null, otraSede = false, teletrabajo = false }) {
  if (origen !== 'DESK' && origen !== 'REMOTE') {
    return { origen: 'Tablet', distancia: null, precision: null, fueraDeZona: false, mapa: null, sede, otraSede,
      teletrabajo: false };
  }
  const u = ubicacion ?? {};
  const conCoordenadas = u.latitud != null && u.longitud != null;
  return {
    origen: origen === 'REMOTE' ? 'App, sin QR' : 'Celular',
    distancia: u.distanciaM != null ? metros(u.distanciaM) : null,
    precision: u.precisionM != null ? `±${metros(u.precisionM)}` : null,
    fueraDeZona: Boolean(u.fueraDeZona) || !conCoordenadas,
    mapa: conCoordenadas ? urlMapa(u.latitud, u.longitud) : null,
    sede,
    otraSede,
    teletrabajo,
  };
}

/** 55 → «55 m»; 1234 → «1,2 km». */
export function metros(valor) {
  return valor >= 1000 ? `${(valor / 1000).toFixed(1).replace('.', ',')} km` : `${valor} m`;
}

/** OpenStreetMap con un marcador en el punto: sin llave ni cuenta. */
export function urlMapa(latitud, longitud) {
  return `https://www.openstreetmap.org/?mlat=${latitud}&mlon=${longitud}#map=18/${latitud}/${longitud}`;
}

/** null = sin entrada; 0 = a tiempo (dentro de la tolerancia); > 0 = minutos de atraso. */
export function minutosDeAtraso(entrada) {
  if (!entrada) {
    return null;
  }
  const tarde = minutosDelDia(entrada) - HORA_ENTRADA;
  return tarde > TOLERANCIA_MIN ? tarde : 0;
}

/** Atrasos primero (el mayor arriba); después por nombre. */
export function ordenarPorAtraso(filas) {
  return [...filas].sort((a, b) => (b.atraso ?? -1) - (a.atraso ?? -1) || a.nombre.localeCompare(b.nombre));
}

export function indicadores(filas) {
  const presentes = filas.filter((f) => f.entrada);
  return {
    presentes: presentes.length,
    aTiempo: presentes.filter((f) => f.atraso === 0).length,
    atrasos: presentes.filter((f) => f.atraso > 0).length,
    salieron: filas.filter((f) => f.salida).length,
    otraSede: filas.filter((f) => f.lugarEntrada?.otraSede || f.lugarSalida?.otraSede).length,
    teletrabajo: filas.filter((f) => f.lugarEntrada?.teletrabajo || f.lugarSalida?.teletrabajo).length,
    fueraDeZona: filas.filter((f) => f.lugarEntrada?.fueraDeZona || f.lugarSalida?.fueraDeZona).length,
  };
}

/** CSV que Excel abre bien: separador ";" (el BOM para las tildes lo agrega la descarga). */
export function csv(filas) {
  const lineas = [['Empleado', 'Entrada', 'Salida', 'Atraso (min)',
    'Origen entrada', 'Sede entrada', 'Otra sede entrada', 'Teletrabajo entrada', 'Fuera de zona entrada',
    'Distancia entrada', 'Mapa entrada',
    'Origen salida', 'Sede salida', 'Otra sede salida', 'Teletrabajo salida', 'Fuera de zona salida',
    'Distancia salida', 'Mapa salida']];
  const columnas = (l) => (l
    ? [l.origen, l.sede ?? '', l.otraSede ? 'Sí' : 'No', l.teletrabajo ? 'Sí' : 'No', l.fueraDeZona ? 'Sí' : 'No',
      l.distancia ?? '', l.mapa ?? '']
    : ['', '', '', '', '', '', '']);
  for (const f of filas) {
    lineas.push([f.nombre, f.entrada ? hora(f.entrada) : '', f.salida ? hora(f.salida) : '', f.atraso ?? '',
      ...columnas(f.lugarEntrada), ...columnas(f.lugarSalida)]);
  }
  return lineas.map((l) => l.map((v) => `"${String(v).replaceAll('"', '""')}"`).join(';')).join('\r\n');
}
