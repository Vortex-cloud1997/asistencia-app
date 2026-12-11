import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';
import { problemaDePin } from '../../main/resources/META-INF/resources/js/empleado/model.js';
import { EmpleadoPresenter } from '../../main/resources/META-INF/resources/js/empleado/presenter.js';
import { errorApi, vistaFalsa } from './apoyo.js';

const EMPRESA = { code: 'demo', name: 'Demo' };
const PERFIL = { nombre: 'Ana', iniciales: 'A', codigo: '01', empresa: EMPRESA, cambiarPin: false };
const TOKEN = { token: 'dcc7b458-199c-4060-a68a-b06afa634b64', estadoRed: 'EN_RED', renovarEnSegundos: 8 };

let vista;
let pwa;
let temporizadores;
const reloj = {
  despues: (f, ms) => { temporizadores.push({ f, ms }); return temporizadores.length; },
  cancelar: () => {},
};

/** Modelo falso: lo que se recuerda vive en memoria. */
function modelo(cambios = {}) {
  return {
    empresaDelEnlace: null,
    empresaGuardada: 'demo',
    cierrePendiente: false,
    olvidarPerfilAntiguo() {},
    version: async () => ({ version: 'abc1234' }),
    perfil: async () => PERFIL,
    empresa: async () => EMPRESA,
    ingresar: async () => PERFIL,
    definirPin: async () => null,
    salir: async () => null,
    token: async () => TOKEN,
    ...cambios,
  };
}

const presentador = (m = modelo(), respuestas = {}) => {
  vista = vistaFalsa({ estaOculta: false, ...respuestas });
  return new EmpleadoPresenter(vista, m, pwa, reloj);
};
const vistas = () => vista.llamadas.filter((l) => l.metodo === 'mostrar').map((l) => l.args[0]);

beforeEach(() => {
  temporizadores = [];
  pwa = { iniciar() {}, revisar() {} };
});

test('PIN propio: 4 dígitos y confirmación igual', () => {
  assert.equal(problemaDePin('12a4', '12a4'), 'El PIN debe tener 4 dígitos.');
  assert.equal(problemaDePin('7395', '7396'), 'Los PIN no coinciden.');
  assert.equal(problemaDePin('7395', '7395'), null);
});

test('con sesión: cargando → qr, dibuja el QR y programa la renovación', async () => {
  const p = presentador();
  await p.iniciar();
  await new Promise(setImmediate);   // deja terminar refrescar()
  assert.deepEqual(vistas(), ['cargando', 'qr']);
  assert.equal(vista.ultima('mostrarQr').args[0], TOKEN.token);
  assert.equal(vista.ultima('mostrarRenovacion').args[0], 8);
  assert.ok(temporizadores.some((t) => t.ms === 8000));
});

test('sin sesión (401): presenta el ingreso de la empresa guardada', async () => {
  const sinSesion = async () => { throw errorApi(401, 'SESION_INVALIDA', 'Vuelve a iniciar sesión.'); };
  await presentador(modelo({ perfil: sinSesion })).iniciar();
  assert.equal(vistas().at(-1), 'login');
  assert.deepEqual(vista.ultima('mostrarErrorLogin').args, [null]);
  assert.equal(vista.ultima('aplicarIdentidad').args[0], EMPRESA);
});

test('sin empresa en el enlace ni guardada: pide el enlace', async () => {
  const sinSesion = async () => { throw errorApi(401, 'SESION_INVALIDA', '…'); };
  await presentador(modelo({ perfil: sinSesion, empresaGuardada: null })).iniciar();
  assert.equal(vistas().at(-1), 'sin-empresa');
});

test('sin conexión: reintenta con espera creciente (5 s, 10 s…)', async () => {
  const caido = async () => { throw errorApi(0, 'SIN_CONEXION', 'No hay conexión con el servidor.'); };
  const p = presentador(modelo({ perfil: caido }));
  await p.iniciar();
  assert.equal(vistas().at(-1), 'sin-conexion');
  assert.equal(vista.ultima('prepararSinConexion').args[0].espera, 5);
  await temporizadores.at(-1).f();
  assert.equal(vista.ultima('prepararSinConexion').args[0].espera, 10);
});

test('PIN temporal: muestra «define tu PIN» y no pide QR', async () => {
  let tokens = 0;
  const m = modelo({ perfil: async () => ({ ...PERFIL, cambiarPin: true }), token: async () => { tokens++; return TOKEN; } });
  await presentador(m).iniciar();
  assert.equal(vistas().at(-1), 'pin');
  assert.equal(tokens, 0);
});

test('en segundo plano no queda un QR en pantalla', async () => {
  const p = presentador();
  await p.iniciar();
  await new Promise(setImmediate);
  p.cambioDeVisibilidad(true);
  assert.equal(vistas().at(-1), 'cargando');
  assert.ok(vista.ultima('limpiarDatosPersonales'));
});

test('fuera de la red: oculta el QR y avisa', async () => {
  const p = presentador(modelo({ token: async () => ({ ...TOKEN, token: null, estadoRed: 'FUERA_DE_RED' }) }));
  await p.iniciar();
  await new Promise(setImmediate);
  assert.equal(vista.ultima('mostrarEstadoRed').args[0], 'FUERA_DE_RED');
  assert.equal(vista.ultima('mostrarQr'), undefined);
  assert.ok(vista.ultima('ocultarQr'));
});

test('salir sin conexión: deja el cierre pendiente y lo completa al reintentar', async () => {
  const m = modelo();
  let caido = true;
  m.salir = async () => { if (caido) throw errorApi(0, 'SIN_CONEXION', '…'); };
  const p = presentador(m);
  await p.iniciar();
  await p.salir();
  assert.equal(m.cierrePendiente, true);
  assert.equal(vistas().at(-1), 'sin-conexion');
  caido = false;
  await temporizadores.at(-1).f();
  assert.equal(m.cierrePendiente, false);
  assert.equal(vistas().at(-1), 'login');
});

test('momento seguro para actualizar: nunca con el QR ni con un PIN a medio escribir', async () => {
  const p = presentador(modelo(), { hayPinEscrito: true });
  p.vistaActual = 'qr';
  assert.equal(p.esMomentoSeguro(), false);
  p.vistaActual = 'login';
  assert.equal(p.esMomentoSeguro(), false);
  p.vistaActual = 'cargando';
  assert.equal(p.esMomentoSeguro(), true);
});

test('enlace de otra empresa con una sesión abierta: avisa y no mezcla identidades', async () => {
  await presentador(modelo({ empresaDelEnlace: 'otra' })).iniciar();
  assert.match(vista.ultima('mostrarAvisoOtraEmpresa').args[0], /sesión abierta en Demo/);
});
