import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';

const SCRIPT = readFileSync(new URL('../../main/resources/META-INF/resources/js/empleado/manifest.js', import.meta.url), 'utf8');

function manifiesto(busqueda, guardada = null, bloqueado = false) {
  const enlaces = [];
  runInNewContext(SCRIPT, {
    URLSearchParams,
    location: { search: busqueda },
    localStorage: { getItem: () => {
      if (bloqueado) throw new Error('SecurityError');
      return guardada;
    } },
    document: { createElement: () => ({}), head: { appendChild: e => enlaces.push(e) } },
  });
  assert.equal(enlaces.length, 1);
  assert.equal(enlaces[0].rel, 'manifest');
  return enlaces[0].href;
}

test('al instalar con almacenamiento vacío, el manifiesto recibe la empresa del enlace', () => {
  assert.equal(manifiesto('?empresa=demo'), 'app.webmanifest?empresa=demo');
});

test('la empresa del enlace prevalece sobre la guardada y se codifica como un solo parámetro', () => {
  assert.equal(manifiesto('?empresa=beta', 'demo'), 'app.webmanifest?empresa=beta');
  assert.equal(manifiesto('?empresa=a%26b'), 'app.webmanifest?empresa=a%26b');
});

test('sin enlace se usa la empresa recordada; sin ninguna se conserva el manifiesto genérico', () => {
  assert.equal(manifiesto('', 'demo'), 'app.webmanifest?empresa=demo');
  assert.equal(manifiesto(''), 'manifest.json');
});

test('bloquear localStorage no impide instalar desde el enlace de la empresa', () => {
  assert.equal(manifiesto('?empresa=demo', null, true), 'app.webmanifest?empresa=demo');
  assert.equal(manifiesto('', null, true), 'manifest.json');
});
