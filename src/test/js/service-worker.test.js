import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, join, normalize } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { runInNewContext } from 'node:vm';

const RAIZ = fileURLToPath(new URL('../../main/', import.meta.url));
const RECURSOS = join(RAIZ, 'resources/META-INF/resources');
const SERVICE_WORKER = join(RAIZ, 'java/com/asistencia/core/infrastructure/in/rest/ServiceWorkerResource.java');

/** Todos los módulos que carga un archivo, siguiendo sus import (solo los locales). */
function modulosDe(archivo, vistos = new Set()) {
  if (vistos.has(archivo)) return vistos;
  vistos.add(archivo);
  const codigo = readFileSync(join(RECURSOS, archivo), 'utf8');
  // import … from '…' y también export … from '…' (reexportar también carga el módulo)
  for (const [, ruta] of codigo.matchAll(/^(?:import|export)\s[^'"]*['"](\.{1,2}\/[^'"]+)['"]/gm)) {
    modulosDe(normalize(join(dirname(archivo), ruta)), vistos);
  }
  return vistos;
}

test('el service worker guarda todos los módulos de la app del empleado', () => {
  const lista = new Set([...readFileSync(SERVICE_WORKER, 'utf8')
    .match(/ARCHIVOS = List\.of\(([\s\S]*?)\);/)[1]
    .matchAll(/"([^"]+)"/g)].map((m) => m[1]));
  const faltan = [...modulosDe('js/empleado/main.js')].filter((m) => !lista.has(m));
  assert.deepEqual(faltan, [], `Agrégalos a ServiceWorkerResource.ARCHIVOS: ${faltan.join(', ')}`);
});

test('los scripts clásicos de la entrada también forman parte del paquete versionado', () => {
  const entrada = readFileSync(join(RECURSOS, 'index.html'), 'utf8');
  const lista = readFileSync(SERVICE_WORKER, 'utf8');
  for (const [, script] of entrada.matchAll(/<script\s+src="([^"]+)"/g)) {
    assert.ok(lista.includes(`"${script}"`), `Falta en el service worker: ${script}`);
  }
});

test('los manifiestos por empresa siempre van a la red y no entran a la caché compartida', () => {
  const oyentes = {};
  const origen = 'https://lab';
  runInNewContext(readFileSync(join(RAIZ, 'resources/pwa/sw-plantilla.js'), 'utf8'), {
    URL,
    VERSION: 'prueba',
    ARCHIVOS: ['index.html', 'manifest.json', 'js/empleado/manifest.js'],
    self: {
      location: { origin: origen },
      registration: { scope: `${origen}/asistencia/` },
      addEventListener: (tipo, f) => { oyentes[tipo] = f; },
    },
  });
  for (const empresa of ['demo', 'beta']) {
    let interceptado = false;
    oyentes.fetch({
      request: { method: 'GET', mode: 'cors', url: `${origen}/asistencia/app.webmanifest?empresa=${empresa}` },
      respondWith: () => { interceptado = true; },
    });
    assert.equal(interceptado, false);
  }
});
