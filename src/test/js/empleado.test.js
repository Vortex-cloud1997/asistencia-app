import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';
import { enlaceDeEmpresa, problemaDePin } from '../../main/resources/META-INF/resources/js/empleado/model.js';
import { EmpleadoPresenter, avisoDeZona, textoDeVersion } from '../../main/resources/META-INF/resources/js/empleado/presenter.js';
import { PROBLEMAS_UBICACION, seguirUbicacion } from '../../main/resources/META-INF/resources/js/shared/ubicacion.js';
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

const EN_LA_OFICINA = { latitud: -2.17, longitud: -79.92, precisionM: 15 };
const conUbicacion = (lectura) => ({ ubicacion: () => ({ mejor: async () => lectura, detener() {} }) });
let sensores;
const presentador = (m = modelo(), respuestas = {}) => {
  vista = vistaFalsa({ estaOculta: false, ...respuestas });
  return new EmpleadoPresenter(vista, m, pwa, reloj, sensores);
};
const vistas = () => vista.llamadas.filter((l) => l.metodo === 'mostrar').map((l) => l.args[0]);

beforeEach(() => {
  temporizadores = [];
  sensores = conUbicacion(EN_LA_OFICINA);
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

test('una instalación sin empresa puede recuperar el enlace sin borrar sus datos', async () => {
  const sinSesion = async () => { throw errorApi(401, 'SESION_INVALIDA', '…'); };
  await presentador(modelo({ perfil: sinSesion, empresaGuardada: null })).iniciar();
  vista.disparar('alRecuperarEnlace', 'https://lab/asistencia/?empresa=demo', 'https://lab/asistencia/');
  assert.deepEqual(vista.ultima('abrirEnlace').args, ['https://lab/asistencia/?empresa=demo']);
});

test('la recuperación no navega a otros sitios ni acepta enlaces sin empresa', async () => {
  const pagina = 'https://lab/asistencia/';
  for (const enlace of ['https://otro/asistencia/?empresa=demo', 'https://lab/panel/?empresa=demo',
    'https://lab/asistencia/', 'javascript:alert(1)', 'demo']) {
    assert.equal(enlaceDeEmpresa(enlace, pagina), null);
  }
  assert.equal(enlaceDeEmpresa(' https://lab/asistencia/index.html?empresa=beta&extra=1#x ', pagina),
    'https://lab/asistencia/?empresa=beta');
  assert.equal(enlaceDeEmpresa('https://lab/?empresa=demo', 'https://lab/index.html'),
    'https://lab/?empresa=demo');
  await presentador().iniciar();
  vista.disparar('alRecuperarEnlace', 'https://otro/?empresa=demo', pagina);
  assert.ok(vista.ultima('mostrarErrorEnlace'));
  assert.equal(vista.ultima('abrirEnlace'), undefined);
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

// ---------- Modo escritorio: el celular escanea el código de la PC ----------
const PERFIL_ESCRITORIO = { ...PERFIL, empresa: { ...EMPRESA, punchMode: 'DESK' } };
const MARCADO = { nombre: 'Ana', tipo: 'ENTRADA', fechaHora: '2026-12-14T13:02:00Z', fueraDeZona: false, distanciaM: 12 };
const ESCRITORIO = {
  escanear: Promise.resolve(TOKEN.token),
  tomarSelfie: Promise.resolve('Zm90bw=='),
};

async function enMarcar(cambios = {}, respuestas = {}) {
  const p = presentador(modelo({ perfil: async () => PERFIL_ESCRITORIO, ...cambios }), { ...ESCRITORIO, ...respuestas });
  await p.iniciar();
  return p;
}

test('modo escritorio: muestra «Marcar» y no pide el QR del celular', async () => {
  let tokens = 0;
  await enMarcar({ token: async () => { tokens++; return TOKEN; } });
  await new Promise(setImmediate);
  assert.deepEqual(vistas(), ['cargando', 'marcar']);
  assert.equal(tokens, 0);
});

test('marcar: escanea, toma la foto y envía el token con la ubicación', async () => {
  let enviado;
  const p = await enMarcar({ marcar: async (datos) => { enviado = datos; return MARCADO; } });
  await p.marcar();
  assert.deepEqual(enviado, { token: TOKEN.token, latitud: -2.17, longitud: -79.92, precisionM: 15, foto: 'Zm90bw==' });
  assert.deepEqual(vista.ultima('mostrarMarcado').args, [MARCADO, null]);
  assert.ok(temporizadores.some((t) => t.ms === 10_000), 'vuelve al botón después de un rato');
  assert.ok(vista.ultima('cancelarEscaneo'), 'apaga la cámara');
});

test('marcar sin ubicación: envía null y avisa por qué quedó fuera de zona', async () => {
  sensores = conUbicacion({ problema: 'DENEGADA' });
  let enviado;
  const p = await enMarcar({ marcar: async (datos) => { enviado = datos; return { ...MARCADO, fueraDeZona: true, distanciaM: null }; } });
  await p.marcar();
  assert.equal(enviado.latitud, null);
  assert.equal(vista.ultima('mostrarMarcado').args[1], PROBLEMAS_UBICACION.DENEGADA);
});

test('cancelar el escaneo: no envía nada y vuelve al botón', async () => {
  let envios = 0;
  const p = await enMarcar({ marcar: async () => { envios++; } }, { escanear: Promise.resolve(null) });
  await p.marcar();
  assert.equal(envios, 0);
  assert.deepEqual(vista.ultima('mostrarPasoMarcar').args, ['listo']);
});

test('sin cámara: explica que falta el permiso', async () => {
  const p = await enMarcar({}, { escanear: Promise.reject(new Error('NotAllowedError')) });
  await p.marcar();
  assert.match(vista.ultima('mostrarErrorMarcar').args[0], /cámara/);
});

test('rechazo del servidor: muestra el motivo y se puede volver a intentar', async () => {
  const otro = async () => { throw errorApi(422, 'TOKEN_DE_OTRO_EMPLEADO', 'Este código es de la PC de otra persona.'); };
  const p = await enMarcar({ marcar: otro });
  await p.marcar();
  assert.deepEqual(vista.ultima('mostrarErrorMarcar').args, ['Este código es de la PC de otra persona.']);
  assert.equal(p.marcando, false);
});

test('celular no registrado o sesión cerrada al marcar: vuelve al ingreso con el mensaje', async () => {
  const cerrada = async () => { throw errorApi(401, 'SESION_REVOCADA', 'Tu sesión fue cerrada.'); };
  const p = await enMarcar({ marcar: cerrada });
  await p.marcar();
  assert.equal(vistas().at(-1), 'login');
  assert.deepEqual(vista.ultima('mostrarErrorLogin').args, ['Tu sesión fue cerrada.']);
});

test('si la empresa volvió a la tablet, recarga el perfil', async () => {
  let perfiles = 0;
  const tablet = async () => { throw errorApi(403, 'EMPRESA_EN_MODO_TABLET', '…'); };
  const p = await enMarcar({ marcar: tablet, perfil: async () => { perfiles++; return PERFIL_ESCRITORIO; } });
  await p.marcar();
  assert.equal(perfiles, 2);
});

test('al pasar a segundo plano mientras escanea: apaga la cámara y no envía', async () => {
  let envios = 0;
  let leer;
  const escaneo = new Promise((r) => { leer = r; });
  const p = await enMarcar({ marcar: async () => { envios++; return MARCADO; } }, { escanear: escaneo });
  const marcando = p.marcar();
  p.cambioDeVisibilidad(true);
  leer(TOKEN.token);
  await marcando;
  assert.equal(envios, 0);
  assert.ok(vista.ultima('cancelarEscaneo'));
});

test('avisoDeZona: en otra sede lo dice, aunque esté dentro de su radio', () => {
  assert.equal(avisoDeZona({ fueraDeZona: false, distanciaM: 20, sede: 'Oficina este', otraSede: true }, EN_LA_OFICINA),
    'Quedó registrada en otra sede: Oficina este.');
});

test('avisoDeZona: nada en la oficina; distancia en m o km si no', () => {
  assert.equal(avisoDeZona({ fueraDeZona: false, distanciaM: 30 }, EN_LA_OFICINA), null);
  assert.match(avisoDeZona({ fueraDeZona: true, distanciaM: 420 }, EN_LA_OFICINA), /a 420 m de la oficina/);
  assert.match(avisoDeZona({ fueraDeZona: true, distanciaM: 1234 }, EN_LA_OFICINA), /a 1\.2 km de la oficina/);
});

// ---------- seguirUbicacion: se queda con la lectura más precisa ----------
/** GPS falso: la prueba decide cuándo llega cada lectura. Reloj falso: la prueba avanza el tiempo. */
function gpsFalso() {
  const gps = { detenido: false };
  gps.watchPosition = (ok, falla) => { gps.leer = (precision, lat = -2.17) => ok({ coords: { latitude: lat, longitude: -79.92, accuracy: precision } }); gps.fallar = (code) => falla({ code }); return 1; };
  gps.clearWatch = () => { gps.detenido = true; };
  return gps;
}
function relojFalso() {
  let ahora = 0;
  const pendientes = new Map();
  let siguiente = 1;
  return {
    despues: (f, ms) => { pendientes.set(siguiente, { f, en: ahora + ms }); return siguiente++; },
    cancelar: (id) => pendientes.delete(id),
    avanzar(ms) {
      ahora += ms;
      for (const [id, { f, en }] of [...pendientes]) if (en <= ahora && pendientes.delete(id)) f();
    },
  };
}

test('seguirUbicacion: una lectura suficiente (≤ 30 m) responde enseguida y deja de escuchar', async () => {
  const gps = gpsFalso();
  const u = seguirUbicacion(gps, { reloj: relojFalso() });
  gps.leer(62.4);   // la primera, gruesa
  gps.leer(8);      // llega una buena
  assert.deepEqual(await u.mejor(), { latitud: -2.17, longitud: -79.92, precisionM: 8 });
  assert.equal(gps.detenido, true);
});

test('seguirUbicacion: si no llega una buena a tiempo, da la mejor que hubo', async () => {
  const gps = gpsFalso();
  const reloj = relojFalso();
  const u = seguirUbicacion(gps, { reloj });
  gps.leer(120);
  gps.leer(62);
  gps.leer(90);     // peor que la anterior: no la reemplaza
  const mejor = u.mejor(3000);
  reloj.avanzar(3000);
  assert.equal((await mejor).precisionM, 62);
});

test('seguirUbicacion: sin ninguna lectura espera la primera, aunque pase el plazo', async () => {
  const gps = gpsFalso();
  const reloj = relojFalso();
  const u = seguirUbicacion(gps, { reloj });
  const mejor = u.mejor(3000);
  reloj.avanzar(5000);
  gps.leer(45);
  assert.equal((await mejor).precisionM, 45);
});

test('seguirUbicacion: permiso negado, sin señal hasta el límite y sin soporte', async () => {
  const negado = gpsFalso();
  const u1 = seguirUbicacion(negado, { reloj: relojFalso() });
  negado.fallar(1);
  assert.deepEqual(await u1.mejor(), { problema: 'DENEGADA' });

  const sinSenal = gpsFalso();
  const reloj = relojFalso();
  const u2 = seguirUbicacion(sinSenal, { reloj, limiteMs: 12_000 });
  sinSenal.fallar(3);   // timeout pasajero: sigue escuchando
  const espera = u2.mejor(3000);
  reloj.avanzar(12_000);
  assert.deepEqual(await espera, { problema: 'SIN_SENAL' });
  assert.equal(sinSenal.detenido, true);

  assert.deepEqual(await seguirUbicacion(null).mejor(), { problema: 'NO_SOPORTADA' });
});

test('marcar: al terminar deja de escuchar la ubicación', async () => {
  let detenida = false;
  sensores = { ubicacion: () => ({ mejor: async () => EN_LA_OFICINA, detener: () => { detenida = true; } }) };
  const p = await enMarcar({ marcar: async () => MARCADO });
  await p.marcar();
  assert.equal(detenida, true);
});

// ---------- Versión del teléfono y del servidor ----------
test('textoDeVersion: solo el servidor, ambas, y el aviso si el teléfono quedó viejo', () => {
  assert.equal(textoDeVersion({ version: '3e43170' }, null, false), 'v·3e43170');
  assert.equal(textoDeVersion({ version: '3e43170' }, 'ac16e24b14a3', false), 'v·3e43170 · app ac16e2');
  assert.equal(textoDeVersion({ version: '3e43170' }, 'c0fca1e401fd', true), 'v·3e43170 · app c0fca1 (se está actualizando)');
});

test('teléfono desactualizado: lo muestra y pide buscar la versión nueva', async () => {
  let busquedas = 0;
  pwa = { iniciar() {}, revisar() {}, versionLocal: async () => 'c0fca1e401fd', buscarActualizacion: () => { busquedas++; } };
  await presentador(modelo({ version: async () => ({ version: '3e43170', app: 'ac16e24b14a3' }) })).iniciar();
  await new Promise(setImmediate);
  assert.equal(vista.ultima('mostrarVersion').args[0], 'v·3e43170 · app c0fca1 (se está actualizando)');
  assert.equal(busquedas, 1);
});

test('teléfono al día: no busca nada', async () => {
  let busquedas = 0;
  pwa = { iniciar() {}, revisar() {}, versionLocal: async () => 'ac16e24b14a3', buscarActualizacion: () => { busquedas++; } };
  await presentador(modelo({ version: async () => ({ version: '3e43170', app: 'ac16e24b14a3' }) })).iniciar();
  await new Promise(setImmediate);
  assert.equal(vista.ultima('mostrarVersion').args[0], 'v·3e43170 · app ac16e2');
  assert.equal(busquedas, 0);
});

// ---------- Cada empleado marca de una forma (la empresa puede mezclar) ----------
test('el perfil decide la pantalla: desde su PC aunque la empresa use tablet, y al revés', async () => {
  await presentador(modelo({ perfil: async () => ({ ...PERFIL, modo: 'DESK' }) }), ESCRITORIO).iniciar();
  assert.equal(vistas().at(-1), 'marcar');

  const conPc = { ...PERFIL, empresa: { ...EMPRESA, punchMode: 'DESK' }, modo: 'TABLET' };
  await presentador(modelo({ perfil: async () => conPc })).iniciar();
  await new Promise(setImmediate);
  assert.equal(vistas().at(-1), 'qr');
});

test('si lo pasan a marcar desde su PC con el QR en pantalla, vuelve a pedir el perfil', async () => {
  let perfiles = 0;
  const m = modelo({
    perfil: async () => { perfiles++; return perfiles === 1 ? PERFIL : { ...PERFIL, modo: 'DESK' }; },
    token: async () => { throw errorApi(403, 'MARCA_DESDE_SU_PC', 'Marcas desde tu PC.'); },
  });
  await presentador(m, ESCRITORIO).iniciar();
  await new Promise(setImmediate);
  await new Promise(setImmediate);
  assert.equal(perfiles, 2);
  assert.equal(vistas().at(-1), 'marcar');
});

test('el modelo da a cada pedido el límite de su tipo', async () => {
  const { EmpleadoModel } = await import('../../main/resources/META-INF/resources/js/empleado/model.js');
  const { ESPERA_CON_FOTO_MS, ESPERA_INGRESO_MS, ESPERA_TOKEN_MS } = await import('../../main/resources/META-INF/resources/js/shared/api.js');
  const pedidos = {};
  const m = new EmpleadoModel({ llamar: async (ruta, opciones = {}) => { pedidos[ruta] = opciones.esperaMs; } });
  await m.token();
  await m.ingresar('01', '1234');
  await m.definirPin('5678');
  await m.marcar({ token: 't' });
  await m.marcarDesdeCasa({});
  await m.perfil();
  assert.equal(pedidos['api/qr/token'], ESPERA_TOKEN_MS);
  assert.equal(pedidos['api/login'], ESPERA_INGRESO_MS);
  assert.equal(pedidos['api/pin'], ESPERA_INGRESO_MS);
  assert.equal(pedidos['api/marcar'], ESPERA_CON_FOTO_MS);
  assert.equal(pedidos['api/teletrabajo/marcar'], ESPERA_CON_FOTO_MS);
  assert.equal(pedidos['api/yo'], undefined, 'las lecturas usan el límite por defecto');
});

// ---------- Aviso de privacidad ----------
const AVISO = { version: 'base-1', text: 'Aviso de Demo', accepted: false, acceptedAt: null };

test('aviso pendiente: muestra el aviso antes del QR y no pide token', async () => {
  let tokens = 0;
  const m = modelo({ perfil: async () => ({ ...PERFIL, avisoPendiente: true }), aviso: async () => AVISO,
    token: async () => { tokens++; return TOKEN; } });
  await presentador(m).iniciar();
  assert.equal(vistas().at(-1), 'aviso');
  assert.deepEqual(vista.ultima('mostrarAviso').args[0], { texto: 'Aviso de Demo', pendiente: true, aceptadoEn: null });
  assert.equal(tokens, 0);
});

test('«Entendido» envía la versión que leyó y vuelve a pedir el perfil', async () => {
  let pendiente = true;
  let enviada = null;
  const m = modelo({
    perfil: async () => ({ ...PERFIL, avisoPendiente: pendiente }),
    aviso: async () => AVISO,
    aceptarAviso: async (version) => { enviada = version; pendiente = false; },
  });
  const p = presentador(m);
  await p.iniciar();
  await p.aceptarAviso();
  await new Promise(setImmediate);
  assert.equal(enviada, 'base-1');
  assert.equal(vistas().at(-1), 'qr');
});

test('si la empresa publicó otra versión mientras la leía: muestra la nueva con el aviso del servidor', async () => {
  let version = 'base-1';
  const m = modelo({
    perfil: async () => ({ ...PERFIL, avisoPendiente: true }),
    aviso: async () => ({ ...AVISO, version }),
    aceptarAviso: async () => { version = 'empresa-1'; throw errorApi(409, 'AVISO_CAMBIO', 'El aviso cambió.'); },
  });
  const p = presentador(m);
  await p.iniciar();
  await p.aceptarAviso();
  assert.equal(vistas().at(-1), 'aviso');
  assert.equal(p.versionAviso, 'empresa-1');
  assert.equal(vista.ultima('mostrarErrorAviso').args[0], 'El aviso cambió.');
});

test('un doble toque en «Entendido» envía una sola vez', async () => {
  let envios = 0;
  let soltar;
  const m = modelo({
    perfil: async () => ({ ...PERFIL, avisoPendiente: true }),
    aviso: async () => AVISO,
    aceptarAviso: () => { envios++; return new Promise((r) => { soltar = r; }); },
  });
  const p = presentador(m);
  await p.iniciar();
  const primero = p.aceptarAviso();
  await p.aceptarAviso();
  soltar();
  await primero;
  assert.equal(envios, 1);
});

test('si al pedir el QR el servidor dice AVISO_PENDIENTE, vuelve a pedir el perfil (y muestra el aviso)', async () => {
  let pendiente = false;
  const m = modelo({
    perfil: async () => ({ ...PERFIL, avisoPendiente: pendiente }),
    aviso: async () => AVISO,
    token: async () => { pendiente = true; throw errorApi(403, 'AVISO_PENDIENTE', 'Lee el aviso.'); },
  });
  await presentador(m).iniciar();
  await new Promise(setImmediate);
  await new Promise(setImmediate);
  assert.equal(vistas().at(-1), 'aviso');
});

test('desde «Privacidad» lo relee ya aceptado: sin «Entendido»', async () => {
  const m = modelo({ aviso: async () => ({ ...AVISO, accepted: true, acceptedAt: '2027-01-05T13:00:00Z' }) });
  const p = presentador(m);
  await p.iniciar();
  await p.abrirAviso();
  assert.equal(vistas().at(-1), 'aviso');
  assert.equal(vista.ultima('mostrarAviso').args[0].pendiente, false);
});
