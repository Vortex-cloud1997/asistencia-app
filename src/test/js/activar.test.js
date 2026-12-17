import assert from 'node:assert/strict';
import { test } from 'node:test';
import { ActivarModel, problemaDeContrasena } from '../../main/resources/META-INF/resources/js/activar/model.js';
import { ActivarPresenter } from '../../main/resources/META-INF/resources/js/activar/presenter.js';
import { errorApi, vistaFalsa } from './apoyo.js';
import { ESPERA_INGRESO_MS } from '../../main/resources/META-INF/resources/js/shared/api.js';

const modelo = (token, llamar = async () => null) => new ActivarModel(token, llamar);

test('contraseña corta o distinta de la confirmación', () => {
  assert.match(problemaDeContrasena('corta', 'corta'), /al menos 10/);
  assert.equal(problemaDeContrasena('una frase larga', 'otra frase larga'), 'Las contraseñas no coinciden.');
  assert.equal(problemaDeContrasena('una frase larga', 'una frase larga'), null);
});

test('sin token: avisa y deshabilita el formulario', () => {
  const vista = vistaFalsa();
  new ActivarPresenter(vista, modelo('')).iniciar();
  assert.match(vista.ultima('mostrarError').args[0], /no es válido/);
  assert.ok(vista.ultima('deshabilitarFormulario'));
});

test('contraseña válida: llama a la API con el token y muestra «listo»', async () => {
  const pedidos = [];
  const vista = vistaFalsa();
  new ActivarPresenter(vista, modelo('abc', async (ruta, op) => { pedidos.push({ ruta, op }); })).iniciar();
  await vista.disparar('alGuardar', 'una frase larga', 'una frase larga');
  assert.deepEqual(pedidos, [{
    ruta: 'api/admin/activate',
    op: { cuerpo: { token: 'abc', password: 'una frase larga' }, esperaMs: ESPERA_INGRESO_MS },
  }]);
  assert.ok(vista.ultima('mostrarListo'));
});

test('contraseña no válida: no llama a la API', async () => {
  let llamadas = 0;
  const vista = vistaFalsa();
  new ActivarPresenter(vista, modelo('abc', async () => { llamadas++; })).iniciar();
  await vista.disparar('alGuardar', 'corta', 'corta');
  assert.equal(llamadas, 0);
  assert.match(vista.ultima('mostrarError').args[0], /al menos 10/);
});

test('error del servidor: muestra su mensaje', async () => {
  const vista = vistaFalsa();
  const falla = async () => { throw errorApi(400, 'ENLACE_NO_VALIDO', 'El enlace no es válido o ya venció. Pide uno nuevo.'); };
  new ActivarPresenter(vista, modelo('abc', falla)).iniciar();
  await vista.disparar('alGuardar', 'una frase larga', 'una frase larga');
  assert.equal(vista.ultima('mostrarError').args[0], 'El enlace no es válido o ya venció. Pide uno nuevo.');
  assert.equal(vista.ultima('mostrarListo'), undefined);
});
