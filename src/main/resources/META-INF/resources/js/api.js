/**
 * Una sola puerta hacia el backend. Rutas RELATIVAS ("api/..."), así la página
 * funciona igual con o sin el prefijo /asistencia.
 */
export class ErrorApi extends Error {
  constructor(estado, motivo, mensaje) {
    super(mensaje);
    this.estado = estado;   // 0 = sin conexión
    this.motivo = motivo;
    this.mensaje = mensaje;
  }
}

export async function api(ruta, { metodo = 'POST', cuerpo, cabeceras = {} } = {}) {
  const opciones = {
    method: metodo,
    credentials: 'same-origin',   // envía la cookie de sesión
    headers: { ...cabeceras },
  };
  if (cuerpo !== undefined) {
    opciones.headers['Content-Type'] = 'application/json';
    opciones.body = JSON.stringify(cuerpo);
  }

  let respuesta;
  try {
    respuesta = await fetch(ruta, opciones);
  } catch {
    throw new ErrorApi(0, 'SIN_CONEXION', 'No hay conexión con el servidor.');
  }

  if (respuesta.status === 204) {
    return null;
  }
  const datos = await respuesta.json().catch(() => null);
  if (!respuesta.ok) {
    throw new ErrorApi(respuesta.status, datos?.motivo ?? 'ERROR',
      datos?.mensaje ?? 'Ocurrió un error inesperado.');
  }
  return datos;
}
