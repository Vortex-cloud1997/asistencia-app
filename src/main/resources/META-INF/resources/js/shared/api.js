/** Rutas relativas: funciona con o sin el prefijo /asistencia. */

/*
 * Límites de tiempo: sin respuesta a tiempo, la petición se cancela y cuenta como sin conexión
 * (la pantalla nunca espera para siempre). Uno por tipo de operación:
 */
/** Lecturas y operaciones comunes: bajo los ~10 s que una persona tolera; la app reintenta sola. */
export const ESPERA_MAXIMA_MS = 8_000;
/** El QR se renueva cada 8 s: el pedido se rinde antes de la siguiente renovación. */
export const ESPERA_TOKEN_MS = 6_000;
/** Ingreso y PIN: la persona está mirando, y el servidor verifica con bcrypt (lento a propósito). */
export const ESPERA_INGRESO_MS = 10_000;
/** Suben una foto (hasta 200 KB): con mala señal, unos 16 s; se deja margen. */
export const ESPERA_CON_FOTO_MS = 30_000;

export class ErrorApi extends Error {
  constructor(estado, motivo, mensaje) {
    super(mensaje);
    this.estado = estado;   // 0 = sin conexión
    this.motivo = motivo;
    this.mensaje = mensaje;
  }
}

export async function api(ruta, { metodo = 'POST', cuerpo, cabeceras = {}, esperaMs = ESPERA_MAXIMA_MS } = {}) {
  const senal = senalConLimite(esperaMs);
  const opciones = {
    method: metodo,
    credentials: 'same-origin',   // envía la cookie de sesión
    headers: { ...cabeceras },
    signal: senal,
  };
  if (cuerpo !== undefined) {
    opciones.headers['Content-Type'] = 'application/json';
    opciones.body = JSON.stringify(cuerpo);
  }

  let respuesta;
  try {
    respuesta = await fetch(ruta, opciones);
  } catch {
    throw sinConexion();   // sin red, o se acabó el tiempo
  }

  if (respuesta.status === 204) {
    return null;
  }
  const datos = await respuesta.json().catch(() => null);
  if (senal.aborted) {   // el tiempo se acabó mientras llegaba el cuerpo: la respuesta está incompleta
    throw sinConexion();
  }
  if (!respuesta.ok) {
    throw new ErrorApi(respuesta.status, datos?.motivo ?? 'ERROR',
      datos?.mensaje ?? 'Ocurrió un error inesperado.');
  }
  return datos;
}

function sinConexion() {
  return new ErrorApi(0, 'SIN_CONEXION', 'No hay conexión con el servidor.');
}

/** AbortSignal.timeout no existe en Safari anterior a la 16: ahí se arma a mano. */
function senalConLimite(ms) {
  if (typeof AbortSignal.timeout === 'function') {
    return AbortSignal.timeout(ms);
  }
  const control = new AbortController();
  setTimeout(() => control.abort(), ms);
  return control.signal;
}
