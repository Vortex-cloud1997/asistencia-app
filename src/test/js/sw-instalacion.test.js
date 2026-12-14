import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const PLANTILLA = readFileSync(new URL('../../main/resources/pwa/sw-plantilla.js', import.meta.url), 'utf8');

/**
 * Carga la plantilla del service worker con un servidor falso. responder(archivo, intento) da el status.
 * Las esperas son inmediatas. Devuelve lo que instaló y cuántos pedidos hubo a la vez como máximo.
 */
function servicioFalso(archivos, responder) {
  const guardados = new Map();
  const borradas = [];
  const intentos = new Map();
  let enVuelo = 0;
  let maximo = 0;
  const entorno = {
    self: { registration: { scope: 'https://lab/asistencia/' }, addEventListener() {} },
    caches: {
      open: async () => ({ put: async (clave, respuesta) => { guardados.set(clave, respuesta.status); } }),
      delete: async (nombre) => { borradas.push(nombre); },
    },
    Request: class { constructor(url) { this.url = url; } },
    fetch: async ({ url }) => {
      enVuelo++;
      maximo = Math.max(maximo, enVuelo);
      await new Promise(setImmediate);
      enVuelo--;
      const intento = (intentos.get(url) ?? 0) + 1;
      intentos.set(url, intento);
      const status = responder(url, intento);
      if (status === 'RED') throw new TypeError('Failed to fetch');
      return { status, ok: status >= 200 && status < 300, headers: { get: () => null } };
    },
    setTimeout: (f) => f(),
  };
  const cargar = new Function(...Object.keys(entorno), 'VERSION', 'ARCHIVOS',
    `${PLANTILLA}\nreturn { instalar };`);
  const { instalar } = cargar(...Object.values(entorno), 'abc', archivos);
  return { instalar, guardados, borradas, intentos, maximo: () => maximo };
}

const ARCHIVOS = Array.from({ length: 23 }, (_, i) => `js/archivo-${i}.js`);

test('nunca pide más de 4 archivos a la vez', async () => {
  const sw = servicioFalso(ARCHIVOS, () => 200);
  await sw.instalar();
  assert.equal(sw.guardados.size, 23);
  assert.ok(sw.maximo() <= 4, `pidió ${sw.maximo()} a la vez`);
});

test('un 429, un 503 o un corte de red pasajeros se reintentan y la instalación termina', async () => {
  const pasajero = { 'js/archivo-3.js': 429, 'js/archivo-7.js': 503, 'js/archivo-9.js': 'RED' };
  const sw = servicioFalso(ARCHIVOS, (url, intento) => (intento === 1 && pasajero[url]) || 200);
  await sw.instalar();
  assert.equal(sw.guardados.size, 23);
  assert.equal(sw.intentos.get('js/archivo-3.js'), 2);
});

test('si un archivo no existe (404), falla sin reintentar y sin guardar nada', async () => {
  const sw = servicioFalso(ARCHIVOS, (url) => (url === 'js/archivo-5.js' ? 404 : 200));
  await assert.rejects(sw.instalar(), /archivo-5/);
  assert.equal(sw.intentos.get('js/archivo-5.js'), 1);
  assert.equal(sw.guardados.size, 0);
});

test('si el 429 no cede después de los reintentos, falla y sigue la versión anterior', async () => {
  const sw = servicioFalso(ARCHIVOS, (url) => (url === 'js/archivo-0.js' ? 429 : 200));
  await assert.rejects(sw.instalar());
  assert.equal(sw.intentos.get('js/archivo-0.js'), 5);   // 1 + 4 reintentos
  assert.equal(sw.guardados.size, 0);
});
