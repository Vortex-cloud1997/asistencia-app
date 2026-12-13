import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';
import { EscritorioPresenter } from '../../main/resources/META-INF/resources/js/escritorio/presenter.js';
import { errorApi, vistaFalsa } from './apoyo.js';

const EMPRESA = { code: 'oficina', name: 'Oficina', punchMode: 'DESK' };
const PERFIL = { nombre: 'Ana', iniciales: 'A', codigo: '01', empresa: EMPRESA, cambiarPin: false };
const QR = { token: 'dcc7b458-199c-4060-a68a-b06afa634b64', expiraEn: '…', renovarEnSegundos: 8 };

let vista;
let temporizadores;
const reloj = {
  despues: (f, ms) => { temporizadores.push({ f, ms }); return temporizadores.length; },
  cancelar: () => {},
};

function modelo(cambios = {}) {
  return {
    empresaDelEnlace: 'oficina',
    empresaGuardada: null,
    perfil: async () => PERFIL,
    empresa: async () => EMPRESA,
    ingresar: async () => PERFIL,
    definirPin: async () => null,
    salir: async () => null,
    qr: async () => QR,
    ...cambios,
  };
}

const presentador = (m = modelo()) => {
  vista = vistaFalsa({ estaOculta: false });
  return new EscritorioPresenter(vista, m, reloj);
};
const vistas = () => vista.llamadas.filter((l) => l.metodo === 'mostrar').map((l) => l.args[0]);
const sinSesion = async () => { throw errorApi(401, 'SESION_INVALIDA', 'Vuelve a iniciar sesión.'); };

beforeEach(() => { temporizadores = []; });

test('con sesión: muestra el QR y programa el siguiente', async () => {
  await presentador().iniciar();
  await new Promise(setImmediate);
  assert.deepEqual(vistas(), ['cargando', 'qr']);
  assert.equal(vista.ultima('mostrarQr').args[0], QR.token);
  assert.ok(temporizadores.some((t) => t.ms === 8000));      // renovación
  assert.ok(temporizadores.some((t) => t.ms === 12000));     // ocultar si no llega el siguiente
});

test('sin sesión: ingreso de la empresa del enlace', async () => {
  await presentador(modelo({ perfil: sinSesion })).iniciar();
  assert.equal(vistas().at(-1), 'login');
  assert.equal(vista.ultima('aplicarIdentidad').args[0], EMPRESA);
});

test('empresa en modo tablet: no muestra el ingreso, explica que se marca con la tablet', async () => {
  const m = modelo({ perfil: sinSesion, empresa: async () => ({ ...EMPRESA, punchMode: 'TABLET' }) });
  await presentador(m).iniciar();
  assert.equal(vistas().at(-1), 'sin-empresa');
  assert.match(vista.ultima('mostrarTextoSinEmpresa').args[0], /tablet de la entrada/);
});

test('la empresa vuelve a tablet con la PC abierta: deja de pedir códigos', async () => {
  const m = modelo({ qr: async () => { throw errorApi(403, 'EMPRESA_EN_MODO_TABLET', 'Tu empresa marca con la tablet de la entrada.'); } });
  await presentador(m).iniciar();
  await new Promise(setImmediate);
  assert.equal(vistas().at(-1), 'sin-empresa');
});

test('ingresar: limpia el PIN y muestra el QR', async () => {
  const p = presentador(modelo({ perfil: sinSesion }));
  await p.iniciar();
  await p.ingresar('01', '7395');
  assert.ok(vista.ultima('limpiarPin'));
  assert.equal(vistas().at(-1), 'qr');
});

test('PIN temporal: pide definir el propio antes del QR', async () => {
  let pedidos = 0;
  await presentador(modelo({ perfil: async () => ({ ...PERFIL, cambiarPin: true }), qr: async () => { pedidos++; return QR; } })).iniciar();
  assert.equal(vistas().at(-1), 'pin');
  assert.equal(pedidos, 0);
});

test('pestaña oculta: no queda el QR en pantalla y al volver se valida otra vez', async () => {
  let perfiles = 0;
  const p = presentador(modelo({ perfil: async () => { perfiles++; return PERFIL; } }));
  await p.iniciar();
  await new Promise(setImmediate);
  p.cambioDeVisibilidad(true);
  assert.equal(vistas().at(-1), 'cargando');
  p.cambioDeVisibilidad(false);
  await new Promise(setImmediate);
  assert.equal(perfiles, 2);
});

test('sin conexión: reintenta con espera creciente', async () => {
  const caido = async () => { throw errorApi(0, 'SIN_CONEXION', '…'); };
  await presentador(modelo({ perfil: caido })).iniciar();
  assert.equal(vistas().at(-1), 'sin-conexion');
  assert.equal(vista.ultima('prepararSinConexion').args[0], 5);
  await temporizadores.at(-1).f();
  assert.equal(vista.ultima('prepararSinConexion').args[0], 10);
});
