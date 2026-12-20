import assert from 'node:assert/strict';
import { mock, test } from 'node:test';
import { actualizarAlAbrir, ESPERA_ACTIVACION_MS } from '../../main/resources/META-INF/resources/js/empleado/pwa.js';

function entorno(waiting, controller = {}) {
  const mensajes = [];
  let recargas = 0;
  let alControlar;
  globalThis.location = { reload: () => { recargas++; } };
  Object.defineProperty(globalThis, 'navigator', { configurable: true, value: {
    serviceWorker: {
      controller,
      getRegistration: async () => ({ waiting: waiting ? { postMessage: m => mensajes.push(m) } : null }),
      addEventListener: (tipo, f, opciones) => {
        assert.equal(tipo, 'controllerchange');
        assert.equal(opciones.once, true);
        alControlar = f;
      },
    },
  } });
  return { mensajes, recargas: () => recargas, activar: () => alControlar() };
}

test('al abrir se aplica una actualización descargada antes de iniciar sesión', async () => {
  mock.timers.enable({ apis: ['setTimeout'] });
  try {
    const e = entorno(true);
    const apertura = actualizarAlAbrir();
    await new Promise(setImmediate);
    assert.deepEqual(e.mensajes, ['ACTIVAR']);
    assert.equal(e.recargas(), 0);
    e.activar();
    assert.equal(await apertura, true);
    assert.equal(e.recargas(), 1);
  } finally { mock.timers.reset(); }
});

test('al abrir se mantiene la recarga de respaldo si el worker no toma el control', async () => {
  mock.timers.enable({ apis: ['setTimeout'] });
  try {
    const e = entorno(true);
    const apertura = actualizarAlAbrir();
    await new Promise(setImmediate);
    mock.timers.tick(ESPERA_ACTIVACION_MS);
    assert.equal(await apertura, true);
    assert.equal(e.recargas(), 1);
  } finally { mock.timers.reset(); }
});

test('sin actualización pendiente o sin controlador la app arranca sin recargarse', async () => {
  for (const [waiting, controller] of [[false, {}], [true, null]]) {
    const e = entorno(waiting, controller);
    assert.equal(await actualizarAlAbrir(), false);
    assert.equal(e.recargas(), 0);
    assert.deepEqual(e.mensajes, []);
  }
});
