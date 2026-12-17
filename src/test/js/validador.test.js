import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';
import { esTokenDeAsistencia } from '../../main/resources/META-INF/resources/js/validador/model.js';
import { ValidadorPresenter } from '../../main/resources/META-INF/resources/js/validador/presenter.js';
import { errorApi, vistaFalsa } from './apoyo.js';

const TOKEN = 'dcc7b458-199c-4060-a68a-b06afa634b64';
let vista;
let reloj;
let pendientes;

/** Reloj falso: el tiempo avanza a mano y los temporizadores se ejecutan cuando la prueba quiere. */
function relojFalso() {
  pendientes = [];
  let ahora = 1_000_000;
  return {
    ahora: () => ahora,
    avanzar: (ms) => { ahora += ms; },
    cada: () => {},
    despues: (f) => pendientes.push(f),
  };
}

function modelo({
  llave = 'llave', latir = async () => null, validar = async () => null,
  identidad = async () => ({ empresa: 'Ferretería Los Andes', sede: 'Sede Centro' }),
} = {}) {
  return { llave, camara: 'user', configurar() {}, latir, validar, identidad };
}

beforeEach(() => {
  vista = vistaFalsa();
  reloj = relojFalso();
});

test('al abrir el quiosco pinta la empresa y la sede de la tablet', async () => {
  await new ValidadorPresenter(vista, modelo(), reloj).cargarIdentidad();
  assert.deepEqual(vista.ultima('pintarIdentidad').args, ['Ferretería Los Andes', 'Sede Centro']);
});

test('si no se puede leer la identidad, deja el encabezado genérico sin romper', async () => {
  const falla = async () => { throw errorApi(0, 'SIN_CONEXION', 'No hay conexión con el servidor.'); };
  await new ValidadorPresenter(vista, modelo({ identidad: falla }), reloj).cargarIdentidad();
  assert.equal(vista.ultima('pintarIdentidad'), undefined);
});

test('reconoce solo los QR de asistencia', () => {
  assert.ok(esTokenDeAsistencia(TOKEN));
  assert.ok(!esTokenDeAsistencia('https://otro-sitio.com'));
});

test('sin llave guardada: pide configurar la tablet', () => {
  new ValidadorPresenter(vista, modelo({ llave: null }), reloj).iniciar();
  assert.ok(vista.ultima('mostrarConfig'));
  assert.equal(vista.ultima('mostrarQuiosco'), undefined);
});

test('con llave: abre el quiosco, la cámara y el latido', () => {
  new ValidadorPresenter(vista, modelo(), reloj).iniciar();
  assert.ok(vista.ultima('mostrarQuiosco'));
  assert.ok(vista.ultima('encenderCamara'));
  assert.ok(vista.ultima('iniciarReloj'));
});

test('QR válido: registra, muestra el resultado y vuelve a «lista» tras la pausa', async () => {
  const marcacion = { nombre: 'Ana', tipo: 'ENTRADA', fechaHora: '2026-12-11T13:00:00Z' };
  const presentador = new ValidadorPresenter(vista, modelo({ validar: async () => marcacion }), reloj);
  await presentador.procesar(TOKEN);
  assert.deepEqual(vista.ultima('mostrarExito').args[0], marcacion);
  assert.deepEqual(vista.ultima('agregarReciente').args[0], marcacion);
  assert.ok(presentador.ocupado);
  pendientes.forEach((f) => f());
  assert.ok(!presentador.ocupado);
  assert.ok(vista.ultima('mostrarEspera'));
});

test('la misma lectura dentro de 5 s se ignora', async () => {
  let validaciones = 0;
  const presentador = new ValidadorPresenter(vista, modelo({ validar: async () => { validaciones++; return {}; } }), reloj);
  await presentador.procesar(TOKEN);
  pendientes.forEach((f) => f());
  reloj.avanzar(1000);
  await presentador.procesar(TOKEN);
  assert.equal(validaciones, 1);
  reloj.avanzar(5000);
  await presentador.procesar(TOKEN);
  assert.equal(validaciones, 2);
});

test('QR que no es de asistencia: avisa sin llamar al servidor', async () => {
  let validaciones = 0;
  const presentador = new ValidadorPresenter(vista, modelo({ validar: async () => { validaciones++; } }), reloj);
  await presentador.procesar('hola');
  assert.equal(validaciones, 0);
  assert.equal(vista.ultima('mostrarError').args[0], 'Este QR no es de asistencia.');
});

test('error al validar: muestra el mensaje del servidor', async () => {
  const falla = async () => { throw errorApi(422, 'TOKEN_YA_USADO', 'Este código ya se usó.'); };
  await new ValidadorPresenter(vista, modelo({ validar: falla }), reloj).procesar(TOKEN);
  assert.equal(vista.ultima('mostrarError').args[0], 'Este código ya se usó.');
});

test('código vencido: lo muestra como aviso (ámbar), no como error', async () => {
  const presentador = new ValidadorPresenter(vista, modelo({
    validar: async () => { throw errorApi(422, 'TOKEN_VENCIDO', 'El código venció. Muestra el nuevo.'); },
  }), reloj);
  await presentador.procesar(TOKEN);
  assert.equal(vista.ultima('mostrarVencido').args[0], 'El código venció. Muestra el nuevo.');
  assert.equal(vista.ultima('mostrarError'), undefined);
});

test('latido con llave revocada (401): vuelve a la configuración', async () => {
  const falla = async () => { throw errorApi(401, 'EQUIPO_NO_AUTORIZADO', 'Este equipo no está registrado.'); };
  await new ValidadorPresenter(vista, modelo({ latir: falla }), reloj).latirSinFallar();
  assert.equal(vista.ultima('mostrarConfig').args[0], 'La llave de este equipo ya no es válida.');
  assert.ok(vista.ultima('detenerCamara'));
});

test('configurar con una llave mala: se queda en la configuración con el aviso', async () => {
  const falla = async () => { throw errorApi(401, 'EQUIPO_NO_AUTORIZADO', '…'); };
  await new ValidadorPresenter(vista, modelo({ llave: null, latir: falla }), reloj).guardarConfig('mala', 'user');
  assert.equal(vista.ultima('mostrarConfig').args[0], 'La llave no es válida.');
  assert.equal(vista.ultima('mostrarQuiosco'), undefined);
});
