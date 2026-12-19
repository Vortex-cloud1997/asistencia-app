import { MOTIVOS_CORRECCION, TIPOS_PERMISO, nombreOrigen } from '../shared/etiquetas.js';
import { hora } from '../shared/tiempo.js';

/**
 * Lo que el empleado ve de su asistencia, en palabras. Aquí no se calcula nada: los estados, los atrasos y los
 * totales llegan del servidor, calculados igual que para RR. HH. Esto solo los traduce y los ordena.
 */

/** Meses que puede ver, además del actual (lo mismo que acepta el servidor). */
export const MESES_ATRAS = 2;

const AVISOS = {
  FALTA_ENTRADA: 'Aún no marcas tu entrada.',
  FALTA_SALIDA: 'Te falta marcar la salida.',
  AYER_SIN_SALIDA: 'Ayer no marcaste la salida: avisa a RR. HH. para que la corrija.',
};

const MESES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre',
  'noviembre', 'diciembre'];
const DIAS_SEMANA = ['Dom', 'Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb'];

const tipo = (t) => (t === 'ENTRADA' ? 'Entrada' : 'Salida');

/** La línea bajo la credencial: «Entrada 08:03 · Salida 13:01» (solo las válidas) y los avisos. */
export function lineaDeHoy({ today, notices = [] }) {
  const validas = (today?.punches ?? []).filter((m) => !m.annulled);
  return {
    marcas: validas.length ? validas.map((m) => `${tipo(m.type)} ${hora(m.at)}`).join(' · ') : null,
    avisos: notices.map((n) => AVISOS[n]).filter(Boolean),
  };
}

/** «2026-12» con hoy «2026-12-18» → ['2026-12', '2026-11', '2026-10']. */
export function mesesDisponibles(hoy) {
  const [anio, mes] = hoy.split('-').map(Number);
  return Array.from({ length: MESES_ATRAS + 1 }, (_, i) => {
    const total = anio * 12 + (mes - 1) - i;
    return `${Math.floor(total / 12)}-${String((total % 12) + 1).padStart(2, '0')}`;
  });
}

/** «2026-12» → «Diciembre 2026». */
export function nombreDelMes(mes) {
  const [anio, numero] = mes.split('-').map(Number);
  const nombre = MESES[numero - 1];
  return `${nombre.charAt(0).toUpperCase()}${nombre.slice(1)} ${anio}`;
}

/** Los totales del mes, en el orden en que se muestran. Un cargo de confianza no tiene atrasos ni ausencias. */
export function totalesDelMes({ controlled, totals }) {
  if (!controlled) return [['Sin salida', totals.incompleteWorkdays]];
  return [
    ['Asistió', totals.attendedDays],
    ['Atrasos', totals.lateCount],
    ['Ausencias', totals.absentDays],
    ['Permisos', totals.justifiedDays],
    ['Sin salida', totals.incompleteWorkdays],
  ];
}

/**
 * El estado de un día: [tono, texto]. tono: 'exito' | 'ambar' | 'peligro' | 'neutro'.
 * null = no se muestra (días que no llegan o fuera de su empleo).
 */
export function estadoDelDia(d) {
  switch (d.status) {
    case 'ASISTIO': return d.minutesLate > 0 ? ['ambar', `Atraso ${d.minutesLate} min`] : ['exito', 'A tiempo'];
    case 'AUSENTE': return ['peligro', 'Ausente'];
    case 'PENDIENTE': return ['neutro', 'Pendiente'];
    case 'JUSTIFICADO': return ['neutro', TIPOS_PERMISO[d.leaveType] ?? 'Permiso'];
    case 'FERIADO': return ['neutro', d.holiday ? `Feriado · ${d.holiday}` : 'Feriado'];
    case 'NO_LABORABLE': return ['neutro', 'No laborable'];
    case 'SIN_HORARIO': return ['neutro', 'Sin horario'];
    case 'SIN_CONTROL': return d.punches.length ? ['neutro', 'Marcó'] : null;
    default: return null;   // FUTURO, NO_APLICA
  }
}

/** Una marca en palabras, con lo que la acompaña. Nunca coordenadas: solo la sede. */
export function marcaEnPalabras(m) {
  const detalles = [nombreOrigen(m.origin), m.site, m.otherSite ? 'otra sede' : null,
    m.remoteWork ? 'teletrabajo' : null, m.origin === 'MANUAL' ? null : (m.withPhoto ? 'con foto' : 'sin foto')]
    .filter(Boolean);
  const motivo = m.reason ? (MOTIVOS_CORRECCION[m.reason] ?? m.reason) : null;
  return {
    texto: `${tipo(m.type)} ${hora(m.at)}`,
    detalle: detalles.join(' · '),
    anulada: m.annulled,
    nota: m.annulled ? `Anulada por RR. HH.${motivo ? ` · ${motivo}` : ''}`
      : (m.origin === 'MANUAL' ? `Agregada por RR. HH.${motivo ? ` · ${motivo}` : ''}` : null),
  };
}

/** Los días que se muestran, del más reciente al más antiguo, listos para pintar. */
export function diasDelMes(mes) {
  return mes.days
    .map((d) => ({ d, estado: estadoDelDia(d) }))
    .filter(({ estado, d }) => estado || d.punches.length)
    .reverse()
    .map(({ d, estado }) => {
      const validas = d.punches.filter((m) => !m.annulled);
      const [anio, numero, dia] = d.date.split('-').map(Number);
      const semana = DIAS_SEMANA[new Date(Date.UTC(anio, numero - 1, dia)).getUTCDay()];
      return {
        fecha: d.date,
        titulo: `${semana} ${dia}`,
        estado: estado ?? ['neutro', 'Marcó'],
        resumen: validas.length ? `${hora(validas[0].at)} → ${validas.length > 1 ? hora(validas.at(-1).at) : '…'}` : '',
        marcas: d.punches.map(marcaEnPalabras),
      };
    });
}
