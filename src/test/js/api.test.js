import assert from 'node:assert/strict';
import { afterEach, test } from 'node:test';
import {
  ESPERA_CON_FOTO_MS, ESPERA_INGRESO_MS, ESPERA_MAXIMA_MS, ESPERA_TOKEN_MS, api,
} from '../../main/resources/META-INF/resources/js/shared/api.js';

const fetchOriginal = globalThis.fetch;
afterEach(() => { globalThis.fetch = fetchOriginal; });

/**
 * Un servidor que nunca responde: solo se rinde cuando el navegador cancela la petición.
 * En Node el reloj de AbortSignal.timeout no mantiene vivo el proceso; el intervalo sí, hasta la cancelación.
 */
function servidorMudo() {
  const pedidos = [];
  globalThis.fetch = (ruta, opciones) => {
    pedidos.push(opciones);
    const vivo = setInterval(() => {}, 1_000);
    return new Promise((_, rechazar) => {
      opciones.signal.addEventListener('abort', () => {
        clearInterval(vivo);
        rechazar(opciones.signal.reason);
      });
    });
  };
  return pedidos;
}

const respuesta = (estado, cuerpo) => new Response(cuerpo === undefined ? null : JSON.stringify(cuerpo), { status: estado });

test('sin respuesta a tiempo, la petición se cancela y cuenta como sin conexión', async () => {
  servidorMudo();
  await assert.rejects(api('api/yo', { metodo: 'GET', esperaMs: 20 }),
    { estado: 0, motivo: 'SIN_CONEXION' });
});

test('toda petición lleva un límite de tiempo', async () => {
  const pedidos = servidorMudo();
  const pedido = api('api/qr/token', { esperaMs: 20 }).catch(() => {});
  assert.ok(pedidos[0].signal instanceof AbortSignal);
  await pedido;
});

test('cada límite respeta su regla', () => {
  assert.ok(ESPERA_MAXIMA_MS <= 10_000, 'bajo los ~10 s de atención');
  assert.ok(ESPERA_TOKEN_MS < 8_000, 'antes de la siguiente renovación del QR (8 s)');
  assert.ok(ESPERA_INGRESO_MS <= 10_000);
  assert.ok(ESPERA_CON_FOTO_MS > ESPERA_MAXIMA_MS, 'subir la foto tiene más margen');
});

test('una respuesta a tiempo se entrega como siempre', async () => {
  globalThis.fetch = async () => respuesta(200, { nombre: 'Ana' });
  assert.deepEqual(await api('api/yo', { metodo: 'GET' }), { nombre: 'Ana' });
});

test('204 devuelve null', async () => {
  globalThis.fetch = async () => respuesta(204);
  assert.equal(await api('api/salir'), null);
});

test('un error del servidor conserva su motivo', async () => {
  globalThis.fetch = async () => respuesta(401, { motivo: 'SESION_INVALIDA', mensaje: 'Ingresa de nuevo.' });
  await assert.rejects(api('api/yo', { metodo: 'GET' }),
    { estado: 401, motivo: 'SESION_INVALIDA', mensaje: 'Ingresa de nuevo.' });
});

test('sin red, el error es SIN_CONEXION', async () => {
  globalThis.fetch = async () => { throw new TypeError('Failed to fetch'); };
  await assert.rejects(api('api/yo', { metodo: 'GET' }), { estado: 0, motivo: 'SIN_CONEXION' });
});
