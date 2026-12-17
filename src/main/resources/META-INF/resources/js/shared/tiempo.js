/**
 * Fechas y horas en la zona de la empresa, sin importar la del equipo. La zona es global por ahora: debe ser la
 * misma que asistencia.zona-horaria del backend.
 */
export const ZONA = 'America/Guayaquil';

const formatoHora = new Intl.DateTimeFormat('es-EC', { timeZone: ZONA, hour: '2-digit', minute: '2-digit', hour12: false });
const formatoHoraSeg = new Intl.DateTimeFormat('es-EC', { timeZone: ZONA, hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false });
const formatoFecha = new Intl.DateTimeFormat('es-EC', { timeZone: ZONA, weekday: 'long', day: 'numeric', month: 'long' });
const formatoCorto = new Intl.DateTimeFormat('es-EC', { timeZone: ZONA, day: '2-digit', month: '2-digit', year: 'numeric' });
const formatoIso = new Intl.DateTimeFormat('en-CA', { timeZone: ZONA });   // en-CA da AAAA-MM-DD

export const hora = (instante) => formatoHora.format(new Date(instante));
export const horaConSegundos = (instante) => formatoHoraSeg.format(new Date(instante));
export const hoyIso = () => formatoIso.format(new Date());
/** «2026-12-16» + 1 → «2026-12-17». Es una fecha de calendario: se calcula en UTC para no tropezar con la zona. */
export function sumarDias(iso, dias) {
  const fecha = new Date(`${iso}T00:00:00Z`);
  fecha.setUTCDate(fecha.getUTCDate() + dias);
  return fecha.toISOString().slice(0, 10);
}

/** "13/12/2026" */
export const fechaCorta = (instante) => formatoCorto.format(new Date(instante));

/** "jueves 3 de diciembre" → "Jueves 3 de diciembre" */
export function fechaLarga(instante = new Date()) {
  const texto = formatoFecha.format(new Date(instante)).replace(',', '');
  return texto.charAt(0).toUpperCase() + texto.slice(1);
}

/** Actualiza un elemento con la hora cada segundo. */
export function relojEn(elemento, { segundos = false } = {}) {
  const pintar = () => {
    elemento.textContent = segundos ? horaConSegundos(Date.now()) : hora(Date.now());
  };
  pintar();
  setInterval(pintar, 1000);
}
