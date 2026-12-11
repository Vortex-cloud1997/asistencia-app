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
        fotoEntrada: null, fotoSalida: null };
    if (r.tipo === 'ENTRADA' && !fila.entrada) {
      fila.entrada = r.fechaHora;
      fila.fotoEntrada = r.conFoto ? r.marcacionId : null;
    }
    if (r.tipo === 'SALIDA') {
      fila.salida = r.fechaHora;
      fila.fotoSalida = r.conFoto ? r.marcacionId : null;
    }
    porPersona.set(r.empleadoId, fila);
  }
  return [...porPersona.values()].map((fila) => ({ ...fila, atraso: minutosDeAtraso(fila.entrada) }));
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
  };
}

/** CSV que Excel abre bien: separador ";" (el BOM para las tildes lo agrega la descarga). */
export function csv(filas) {
  const lineas = [['Empleado', 'Entrada', 'Salida', 'Atraso (min)']];
  for (const f of filas) {
    lineas.push([f.nombre, f.entrada ? hora(f.entrada) : '', f.salida ? hora(f.salida) : '', f.atraso ?? '']);
  }
  return lineas.map((l) => l.map((v) => `"${String(v).replaceAll('"', '""')}"`).join(';')).join('\r\n');
}
