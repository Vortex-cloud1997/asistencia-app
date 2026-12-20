import assert from 'node:assert/strict';
import { before, mock, test } from 'node:test';

/**
 * pwa.js vive en el navegador: aquí se le dan un navigator, un document y un location falsos.
 * Escenario: hay una versión nueva esperando y el presentador dice que es un momento seguro.
 */
const recargas = [];
const mensajes = [];
const oyentes = {};
const registros = [];
let pwa;

before(async () => {
  const elemento = () => ({ hidden: true, addEventListener() {} });
  globalThis.document = { getElementById: elemento, addEventListener() {} };
  globalThis.window = { addEventListener() {} };
  globalThis.matchMedia = () => ({ matches: false });
  globalThis.location = { reload: () => recargas.push(Date.now()) };
  const registro = {
    waiting: { postMessage: (m) => mensajes.push(m) },
    addEventListener() {},
    update: async () => {},
  };
  Object.defineProperty(globalThis, 'navigator', {
    configurable: true,
    value: {
      userAgent: 'Android',
      serviceWorker: {
        controller: {},   // ya hay una versión instalada: la que espera es una actualización
        register: async (...args) => { registros.push(args); return registro; },
        addEventListener: (evento, f) => { oyentes[evento] = f; },
      },
    },
  });
  pwa = await import('../../main/resources/META-INF/resources/js/empleado/pwa.js');
});

test('si la versión nueva no toma el control, se recarga igual tras el límite', async () => {
  mock.timers.enable({ apis: ['setTimeout'] });
  try {
    let vaciada = false;
    pwa.iniciarPwa({ esMomentoSeguro: () => true, antesDeActualizar: () => { vaciada = true; } });
    await new Promise((listo) => { setImmediate(listo); });   // register() resuelve

    assert.deepEqual(registros, [['sw.js', { updateViaCache: 'none' }]]);

    assert.ok(vaciada, 'muestra «Actualizando tu credencial…»');
    assert.deepEqual(mensajes, ['ACTIVAR']);
    assert.equal(recargas.length, 0, 'primero espera a controllerchange');

    mock.timers.tick(pwa.ESPERA_ACTIVACION_MS - 1);
    assert.equal(recargas.length, 0);
    mock.timers.tick(1);
    assert.equal(recargas.length, 1, 'no queda en «Actualizando…» para siempre');
  } finally {
    mock.timers.reset();
  }
});
