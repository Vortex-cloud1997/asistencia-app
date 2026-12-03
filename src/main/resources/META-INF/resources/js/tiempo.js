/**
 * Fechas y horas SIEMPRE en la zona de la empresa, aunque el equipo tenga otra configurada.
 * Prototipo: la zona está fija aquí; luego puede venir del backend.
 */
export const ZONA = 'America/Guayaquil';

const formatoHora = new Intl.DateTimeFormat('es-EC', { timeZone: ZONA, hour: '2-digit', minute: '2-digit', hour12: false });
const formatoHoraSeg = new Intl.DateTimeFormat('es-EC', { timeZone: ZONA, hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false });
const formatoFecha = new Intl.DateTimeFormat('es-EC', { timeZone: ZONA, weekday: 'long', day: 'numeric', month: 'long' });
const formatoIso = new Intl.DateTimeFormat('en-CA', { timeZone: ZONA });   // en-CA da AAAA-MM-DD

export const hora = (instante) => formatoHora.format(new Date(instante));
export const horaConSegundos = (instante) => formatoHoraSeg.format(new Date(instante));
export const hoyIso = () => formatoIso.format(new Date());

/** "jueves 3 de diciembre" → "Jueves 3 de diciembre" */
export function fechaLarga(instante = new Date()) {
  const texto = formatoFecha.format(new Date(instante)).replace(',', '');
  return texto.charAt(0).toUpperCase() + texto.slice(1);
}

/** Minutos desde la medianoche, en la zona de la empresa. */
export function minutosDelDia(instante) {
  const [h, m] = formatoHora.format(new Date(instante)).split(':').map(Number);
  return h * 60 + m;
}

/** Actualiza un elemento con la hora cada segundo. */
export function relojEn(elemento, { segundos = false } = {}) {
  const pintar = () => {
    elemento.textContent = segundos ? horaConSegundos(Date.now()) : hora(Date.now());
  };
  pintar();
  setInterval(pintar, 1000);
}
