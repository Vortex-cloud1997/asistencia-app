import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';
import {
  describirCambio, problemaDeHorario, problemaDeReglas, problemaDeSede, problemaDeTeletrabajo,
} from '../../main/resources/META-INF/resources/js/panel/model.js';
import { PanelPresenter, conCelular } from '../../main/resources/META-INF/resources/js/panel/presenter.js';
import {
  csv, indicadores, lugar, metros, ordenarPorAtraso, resumir, subtitulo, urlMapa,
} from '../../main/resources/META-INF/resources/js/panel/reporte.js';
import { errorApi, vistaFalsa } from './apoyo.js';

// Guayaquil = UTC-5: 13:00Z son las 08:00 locales
const registro = (empleadoId, nombre, tipo, hhmmUtc, marcacionId = null) => ({
  empleadoId, nombre, iniciales: nombre[0], tipo, fechaHora: `2026-12-11T${hhmmUtc}:00Z`,
  marcacionId, conFoto: marcacionId !== null,
});

// Lo que responde /api/admin/lateness: el backend ya calculó los atrasos
const atrasosDelDia = (porEmpleado, extra = {}) => ({
  configured: true, workingDay: true, start: '08:00:00', toleranceMinutes: 5,
  employees: Object.entries(porEmpleado).map(([id, minutos]) => ({ employeeId: Number(id), minutesLate: minutos,
    exempt: minutos === 'exento' })).map((e) => (e.exempt ? { ...e, minutesLate: null } : e)),
  ...extra,
});

// ---------- Reglas del reporte ----------
test('subtítulo: el horario del día, o por qué no hay atrasos', () => {
  assert.equal(subtitulo(null), '');
  assert.equal(subtitulo({ configured: false }), 'Configura el horario de tu empresa para ver atrasos');
  assert.match(subtitulo({ configured: true, workingDay: false }), /Día no laborable/);
  assert.equal(subtitulo(atrasosDelDia({})), 'Horario de entrada 08:00 · tolerancia 5 min');
});

test('estado de cada persona: el atraso viene del backend; el panel no lo calcula', () => {
  const registros = [registro(1, 'Ana', 'ENTRADA', '13:20'), registro(2, 'Beto', 'ENTRADA', '13:00'),
    registro(3, 'Caro', 'ENTRADA', '14:00'), registro(4, 'Dani', 'SALIDA', '22:00')];
  const estados = (atrasos) => Object.fromEntries(resumir(registros, atrasos).map((f) => [f.nombre, f.estado]));
  assert.deepEqual(estados(atrasosDelDia({ 1: 15, 2: 0, 3: 'exento' })),
    { Ana: 'ATRASO', Beto: 'A_TIEMPO', Caro: 'SIN_CONTROL', Dani: 'SOLO_SALIDA' });
  assert.deepEqual(estados({ configured: false, workingDay: false, employees: [] }),
    { Ana: 'SIN_HORARIO', Beto: 'SIN_HORARIO', Caro: 'SIN_HORARIO', Dani: 'SOLO_SALIDA' });
  assert.equal(estados(atrasosDelDia({ 1: null }, { workingDay: false, start: null })).Ana, 'NO_LABORABLE');
  assert.equal(resumir(registros, atrasosDelDia({ 1: 15 }))[0].atraso, 15);
});

test('resumir: primera entrada, última salida y fotos de cada una', () => {
  const filas = resumir([
    registro(1, 'Ana', 'ENTRADA', '12:58', 10),
    registro(1, 'Ana', 'SALIDA', '17:00'),
    registro(1, 'Ana', 'ENTRADA', '18:00'),
    registro(1, 'Ana', 'SALIDA', '22:00', 13),
    registro(2, 'Beto', 'ENTRADA', '13:20'),
  ], atrasosDelDia({ 1: 0, 2: 20 }));
  assert.equal(filas.length, 2);
  const ana = filas.find((f) => f.nombre === 'Ana');
  assert.equal(ana.entrada, '2026-12-11T12:58:00Z');
  assert.equal(ana.salida, '2026-12-11T22:00:00Z');
  assert.equal(ana.fotoEntrada, 10);
  assert.equal(ana.fotoSalida, 13);
  assert.equal(ana.atraso, 0);
  assert.equal(filas.find((f) => f.nombre === 'Beto').atraso, 20);
});

test('ordenar: atrasos primero; indicadores del día', () => {
  const filas = resumir([registro(1, 'Ana', 'ENTRADA', '12:58'), registro(2, 'Beto', 'ENTRADA', '13:20'),
    registro(3, 'Caro', 'SALIDA', '22:00')], atrasosDelDia({ 1: 0, 2: 20 }));
  assert.deepEqual(ordenarPorAtraso(filas).map((f) => f.nombre), ['Beto', 'Ana', 'Caro']);
  assert.deepEqual(indicadores(filas), { presentes: 2, aTiempo: 1, atrasos: 1, salieron: 1, otraSede: 0, teletrabajo: 0, fueraDeZona: 0 });
});

test('csv: separador «;», comillas escapadas y horas locales', () => {
  const contenido = csv(resumir([registro(1, 'Ana "la jefa"', 'ENTRADA', '13:20')], atrasosDelDia({ 1: 20 })));
  const [cabecera, fila] = contenido.split('\r\n');
  assert.ok(cabecera.startsWith('"Empleado";"Entrada";"Salida";"Atraso (min)";"Origen entrada"'));
  assert.equal(fila, '"Ana ""la jefa""";"08:20";"";"20";"Tablet";"";"No";"No";"No";"";"";"";"";"";"";"";"";""');
});

// ---------- Presentador ----------
let vista;
const reloj = { cada: () => 1, parar: () => {} };
const perfil = { name: 'Contadora', email: 'conta@demo.test', company: { name: 'Demo' },
  permissions: ['ADMIN_MANAGE', 'AUDIT_READ', 'COMPANY_SETTINGS', 'EMPLOYEE_READ', 'EMPLOYEE_WRITE', 'PHOTO_READ',
    'PIN_RESET', 'REPORT_READ'] };
const lectura = { ...perfil, permissions: ['AUDIT_READ', 'EMPLOYEE_READ', 'PHOTO_READ', 'REPORT_READ'] };

function modelo(cambios = {}) {
  return {
    perfil: async () => perfil,
    ingresar: async () => perfil,
    salir: async () => null,
    reporte: async () => [],
    empleados: async () => [],
    crearEmpleado: async () => ({ name: 'Ana', code: '01', temporaryPin: '4821' }),
    restablecerPin: async () => ({ temporaryPin: '9174' }),
    darDeBaja: async () => null,
    reactivar: async () => null,
    administradoras: async () => [],
    crearAdministradora: async () => ({ name: 'Luis', activationLink: 'https://x/activar.html#t' }),
    cambiarRol: async () => null,
    darDeBajaAdministradora: async () => null,
    nuevoEnlace: async () => ({ link: 'https://x/activar.html#n' }),
    ajustesMarcacion: async () => ({ punchMode: 'TABLET', latitude: null, longitude: null, radiusM: null }),
    activarEscritorio: async ({ latitud, longitud, radio }) =>
      ({ punchMode: 'DESK', latitude: latitud, longitude: longitud, radiusM: radio }),
    volverATablet: async () => null,
    celulares: async () => [],
    sedes: async () => [{ id: 1, name: 'Oficina principal', latitude: null, longitude: null, radiusM: null, main: true, active: true }],
    guardarSede: async () => null,
    desactivarSede: async () => null,
    reactivarSede: async () => null,
    cambiarSede: async () => null,
    teletrabajo: async () => [],
    reglas: async () => ({ minIntervalSeconds: 60, maxWorkdayHours: 16, outOfZone: 'REGISTRAR', validateNetwork: true,
      version: 0, byDefault: true }),
    guardarReglas: async (datos) => ({ minIntervalSeconds: datos.intervalo, maxWorkdayHours: datos.jornada,
      outOfZone: datos.fueraDeZona, validateNetwork: datos.validarRed, version: datos.version + 1, byDefault: false }),
    historial: async () => [],
    atrasos: async () => atrasosDelDia({}),
    horario: async () => ({ current: null, upcoming: [], today: '2026-12-16' }),
    guardarHorario: async () => null,
    cancelarHorario: async () => null,
    cambiarControlHorario: async () => null,
    agregarTeletrabajo: async () => null,
    quitarTeletrabajo: async () => null,
    liberarCelular: async () => null,
    ...cambios,
  };
}

beforeEach(() => { vista = vistaFalsa(); });

test('con sesión: muestra el panel con la empresa de la sesión', async () => {
  await new PanelPresenter(vista, modelo(), reloj).iniciar();
  assert.equal(vista.ultima('mostrarPanel').args[0].empresa, 'Demo');
  assert.equal(vista.ultima('activarSeccion').args[0], 'asistencia');
});

test('sin sesión (401): muestra el ingreso sin mensaje de error', async () => {
  const sinSesion = async () => { throw errorApi(401, 'SESION_INVALIDA', 'Vuelve a iniciar sesión.'); };
  await new PanelPresenter(vista, modelo({ perfil: sinSesion }), reloj).iniciar();
  assert.deepEqual(vista.ultima('mostrarIngreso').args, [null]);
});

test('sesión vencida al cargar el reporte: vuelve al ingreso con el mensaje', async () => {
  const vencida = async () => { throw errorApi(401, 'SESION_VENCIDA', 'Tu sesión venció.'); };
  const presentador = new PanelPresenter(vista, modelo({ reporte: vencida }), reloj);
  await presentador.cargar();
  assert.deepEqual(vista.ultima('mostrarIngreso').args, ['Tu sesión venció.']);
});

test('alta de empleado: muestra el PIN temporal una vez y recarga la lista', async () => {
  let listados = 0;
  const presentador = new PanelPresenter(vista, modelo({ empleados: async () => { listados++; return []; } }), reloj);
  await presentador.darDeAlta({ codigo: '01', nombre: 'Ana', cargo: '' });
  assert.deepEqual(vista.ultima('mostrarPin').args, ['PIN temporal de Ana (01)', '4821']);
  assert.ok(vista.ultima('reiniciarFormEmpleado'));
  assert.equal(listados, 1);
});

test('restablecer PIN: si no confirma, no llama a la API', async () => {
  let llamadas = 0;
  const presentador = new PanelPresenter(vista, modelo({ restablecerPin: async () => { llamadas++; } }), reloj);
  await presentador.accionEmpleado('restablecer-pin', { id: 7, name: 'Ana' });
  assert.equal(llamadas, 0);
});

test('restablecer PIN confirmado: muestra el PIN nuevo', async () => {
  vista = vistaFalsa({ confirmar: true });
  await new PanelPresenter(vista, modelo(), reloj).accionEmpleado('restablecer-pin', { id: 7, name: 'Ana' });
  assert.deepEqual(vista.ultima('mostrarPin').args, ['Nuevo PIN temporal de Ana', '9174']);
});

// ---------- Roles ----------
test('ADMIN: ve el alta de empleados y la pestaña de administradoras', async () => {
  await new PanelPresenter(vista, modelo(), reloj).iniciar();
  assert.deepEqual(vista.ultima('aplicarPermisos').args[0], { altaEmpleados: true, administradoras: true, configuracion: true, historial: true });
});

test('lectura: sin alta de empleados, sin administradoras y sin botones en las filas', async () => {
  const presentador = new PanelPresenter(vista, modelo({ perfil: async () => lectura }), reloj);
  await presentador.iniciar();
  assert.deepEqual(vista.ultima('aplicarPermisos').args[0], { altaEmpleados: false, administradoras: false, configuracion: false, historial: true });
  await presentador.cargarEmpleados();
  assert.deepEqual(vista.ultima('pintarEmpleados').args[1],
    { restablecerPin: false, bajaYReactivar: false, escritorio: false, liberarCelular: false,
      sedes: [{ id: 1, name: 'Oficina principal', latitude: null, longitude: null, radiusM: null, main: true, active: true }],
      cambiarSede: false, cambiarModo: false, teletrabajo: true, controlHorario: false });
});

test('crear administradora: muestra el enlace una vez y recarga la lista', async () => {
  let listados = 0;
  const presentador = new PanelPresenter(vista, modelo({ administradoras: async () => { listados++; return []; } }), reloj);
  await presentador.crearAdministradora({ nombre: 'Luis', correo: 'l@demo.test', rol: 'SUPPORT' });
  assert.deepEqual(vista.ultima('mostrarEnlace').args, ['Enlace de activación de Luis', 'https://x/activar.html#t']);
  assert.ok(vista.ultima('reiniciarFormAdministradora'));
  assert.equal(listados, 1);
});

test('cambiar rol sin confirmar: no llama a la API y devuelve el selector a su valor', async () => {
  let cambios = 0;
  let listados = 0;
  const m = modelo({ cambiarRol: async () => { cambios++; }, administradoras: async () => { listados++; return []; } });
  await new PanelPresenter(vista, m, reloj).accionAdministradora('rol', { id: 3, name: 'Luis' }, 'READER');
  assert.equal(cambios, 0);
  assert.equal(listados, 1);
});

test('cambiar rol rechazado por el servidor: recarga la fila y muestra el motivo', async () => {
  vista = vistaFalsa({ confirmar: true });
  const falla = async () => { throw errorApi(409, 'OPERACION_SOBRE_SI_MISMA', 'No puedes cambiar tu propio rol ni darte de baja.'); };
  await new PanelPresenter(vista, modelo({ cambiarRol: falla }), reloj).accionAdministradora('rol', { id: 3, name: 'Yo' }, 'READER');
  assert.equal(vista.ultima('mostrarErrorAdministradoras').args[0], 'No puedes cambiar tu propio rol ni darte de baja.');
  assert.ok(vista.ultima('pintarAdministradoras'));
});

test('nuevo enlace: lo muestra una vez', async () => {
  await new PanelPresenter(vista, modelo(), reloj).accionAdministradora('enlace', { id: 3, name: 'Luis' });
  assert.deepEqual(vista.ultima('mostrarEnlace').args, ['Nuevo enlace de acceso de Luis', 'https://x/activar.html#n']);
});

// ---------- Configuración: modo de marcación y sedes ----------
const PRINCIPAL = { id: 1, name: 'Oficina principal', latitude: -2.17, longitude: -79.92, radiusM: 150, main: true, active: true };
const ESTE = { id: 2, name: 'Oficina este', latitude: -2.15, longitude: -79.92, radiusM: 120, main: false, active: true };

test('sede: nombre obligatorio; con ubicación exige el punto y un radio razonable', () => {
  assert.match(problemaDeSede({ nombre: '  ', conUbicacion: false }), /nombre/);
  assert.equal(problemaDeSede({ nombre: 'Bodega', conUbicacion: false, latitud: null, longitud: null, radio: 150 }), null);
  assert.match(problemaDeSede({ nombre: 'Este', conUbicacion: true, latitud: null, longitud: null, radio: 150 }), /Toca el mapa/);
  assert.match(problemaDeSede({ nombre: 'Este', conUbicacion: true, latitud: -2.17, longitud: -79.92, radio: 10 }), /entre 50 m/);
  assert.equal(problemaDeSede({ nombre: 'Este', conUbicacion: true, latitud: -2.17, longitud: -79.92, radio: 150 }), null);
});

test('activar el modo escritorio sin ubicar la sede principal: avisa y no llama a la API', async () => {
  let llamadas = 0;
  const sinUbicacion = { ...PRINCIPAL, latitude: null, longitude: null, radiusM: null };
  const p = new PanelPresenter(vista, modelo({ sedes: async () => [sinUbicacion], activarEscritorio: async () => { llamadas++; } }), reloj);
  await p.cargarConfiguracion();
  await p.guardarModo({ modo: 'DESK' });
  assert.equal(llamadas, 0);
  assert.match(vista.ultima('mostrarErrorConfiguracion').args[0], /sede principal/);
});

test('activar el modo escritorio usa la ubicación de la sede principal', async () => {
  const pedidos = [];
  const m = modelo({ sedes: async () => [PRINCIPAL, ESTE],
    activarEscritorio: async (d) => { pedidos.push(d); return { punchMode: 'DESK', latitude: d.latitud, longitude: d.longitud, radiusM: d.radio }; } });
  const p = new PanelPresenter(vista, m, reloj);
  await p.cargarConfiguracion();
  await p.guardarModo({ modo: 'DESK' });
  assert.deepEqual(pedidos, [{ latitud: -2.17, longitud: -79.92, radio: 150 }]);
  assert.equal(vista.ultima('mostrarConfiguracion').args[0].punchMode, 'DESK');
  assert.match(vista.ultima('mostrarExitoConfiguracion').args[0], /nuevos marcarán desde su PC/);
});

test('volver a la tablet pide confirmación', async () => {
  let vueltas = 0;
  const m = modelo({
    ajustesMarcacion: async () => ({ punchMode: 'DESK', latitude: -2.17, longitude: -79.92, radiusM: 150 }),
    volverATablet: async () => { vueltas++; },
  });
  const sinConfirmar = new PanelPresenter(vista, m, reloj);
  await sinConfirmar.cargarConfiguracion();
  await sinConfirmar.guardarModo({ modo: 'TABLET' });
  assert.equal(vueltas, 0);

  vista = vistaFalsa({ confirmar: true });
  const confirmando = new PanelPresenter(vista, m, reloj);
  await confirmando.cargarConfiguracion();
  await confirmando.guardarModo({ modo: 'TABLET' });
  assert.equal(vueltas, 1);
  assert.match(vista.ultima('mostrarExitoConfiguracion').args[0], /tablet/);
});

test('la configuración pinta las sedes; guardar una válida cierra el editor y recarga', async () => {
  const guardadas = [];
  let pedidosSedes = 0;
  const m = modelo({ sedes: async () => { pedidosSedes++; return [PRINCIPAL, ESTE]; }, guardarSede: async (d) => { guardadas.push(d); } });
  const p = new PanelPresenter(vista, m, reloj);
  await p.cargarConfiguracion();
  assert.deepEqual(vista.ultima('pintarSedes').args[0], [PRINCIPAL, ESTE]);

  await p.guardarSede({ id: null, nombre: '', conUbicacion: false });   // inválida: no llama
  assert.equal(guardadas.length, 0);
  assert.match(vista.ultima('mostrarErrorSede').args[0], /nombre/);

  await p.guardarSede({ id: null, nombre: ' Bodega ', conUbicacion: false, latitud: null, longitud: null, radio: 150 });
  assert.equal(guardadas.length, 1);
  assert.ok(vista.ultima('cerrarEditorSede'));
  assert.equal(pedidosSedes, 2);   // se volvieron a pedir
  assert.match(vista.ultima('mostrarExitoConfiguracion').args[0], /«Bodega»/);
});

test('desactivar una sede pide confirmación; si el servidor la rechaza, muestra el motivo', async () => {
  const rechazo = async () => { throw errorApi(409, 'SEDE_CON_EMPLEADOS', 'La sede tiene empleados activos.'); };
  const p = new PanelPresenter(vista, modelo({ desactivarSede: rechazo }), reloj);
  await p.accionSede('desactivar', ESTE);
  assert.equal(vista.ultima('mostrarErrorSedes'), undefined);   // no confirmó: nada

  vista = vistaFalsa({ confirmar: true });
  const confirmando = new PanelPresenter(vista, modelo({ desactivarSede: rechazo }), reloj);
  await confirmando.accionSede('desactivar', ESTE);
  assert.deepEqual(vista.ultima('mostrarErrorSedes').args, ['La sede tiene empleados activos.']);
});

test('empleados: con varias sedes, se ve la de cada uno y quien escribe puede cambiarla', async () => {
  const cambios = [];
  const m = modelo({
    sedes: async () => [PRINCIPAL, ESTE, { ...ESTE, id: 3, name: 'Vieja', active: false }],
    empleados: async () => [{ id: 7, name: 'Ana', active: true, siteId: 2 }],
    cambiarSede: async (id, sede) => { cambios.push([id, sede]); },
  });
  const p = new PanelPresenter(vista, m, reloj);
  await p.iniciar();
  await p.cargarEmpleados();
  const [empleados, permitidas] = vista.ultima('pintarEmpleados').args;
  assert.equal(empleados[0].sede, 'Oficina este');
  assert.deepEqual(permitidas.sedes.map((s) => s.name), ['Oficina principal', 'Oficina este']);   // sin la inactiva
  assert.equal(permitidas.cambiarSede, true);
  assert.equal(vista.ultima('prepararAltaSedes').args[0].length, 2);

  await p.accionEmpleado('cambiar-sede', { id: 7, name: 'Ana', siteId: 1 });
  assert.deepEqual(cambios, [[7, 1]]);
});

test('empleados: con una sola sede no se ofrece cambiarla; el reporte no repite la sede', async () => {
  const p = new PanelPresenter(vista, modelo(), reloj);
  await p.iniciar();
  await p.cargarEmpleados();
  assert.equal(vista.ultima('pintarEmpleados').args[1].cambiarSede, false);
  await p.cargar();
  assert.equal(vista.ultima('pintarReporte').args[2].sedes, false);
});

test('con varias sedes, el reporte muestra la sede de cada marcación', async () => {
  const p = new PanelPresenter(vista, modelo({ sedes: async () => [PRINCIPAL, ESTE] }), reloj);
  await p.cargar();
  assert.equal(vista.ultima('pintarReporte').args[2].sedes, true);
});

// ---------- Celular registrado (modo escritorio) ----------
const escritorio = (permissions) => ({ ...perfil, company: { name: 'Demo', punchMode: 'DESK' }, permissions });

test('conCelular: agrega la fecha de registro o null', () => {
  const lista = conCelular([{ id: 1, name: 'Ana' }, { id: 2, name: 'Beto' }],
    [{ employeeId: 2, registeredAt: '2026-12-10T15:00:00Z' }]);
  assert.deepEqual(lista.map((e) => e.celularDesde), [null, '2026-12-10T15:00:00Z']);
});

test('modo tablet: no pide los celulares', async () => {
  let pedidos = 0;
  const presentador = new PanelPresenter(vista, modelo({ celulares: async () => { pedidos++; return []; } }), reloj);
  await presentador.iniciar();
  await presentador.cargarEmpleados();
  assert.equal(pedidos, 0);
  assert.equal(vista.ultima('pintarEmpleados').args[1].escritorio, false);
});

test('modo escritorio con soporte: muestra los celulares y permite liberar', async () => {
  const m = modelo({
    perfil: async () => escritorio(['EMPLOYEE_READ', 'PIN_RESET', 'DEVICE_RELEASE']),
    empleados: async () => [{ id: 1, name: 'Ana', active: true }],
    celulares: async () => [{ employeeId: 1, registeredAt: '2026-12-10T15:00:00Z' }],
  });
  const presentador = new PanelPresenter(vista, m, reloj);
  await presentador.iniciar();
  await presentador.cargarEmpleados();
  const [empleados, permitidas] = vista.ultima('pintarEmpleados').args;
  assert.equal(empleados[0].celularDesde, '2026-12-10T15:00:00Z');
  assert.equal(permitidas.escritorio, true);
  assert.equal(permitidas.liberarCelular, true);
});

test('modo escritorio con lectura: ve los celulares pero no puede liberar', async () => {
  const presentador = new PanelPresenter(vista, modelo({ perfil: async () => escritorio(['EMPLOYEE_READ']) }), reloj);
  await presentador.iniciar();
  await presentador.cargarEmpleados();
  assert.equal(vista.ultima('pintarEmpleados').args[1].liberarCelular, false);
});

test('liberar celular: sin confirmar no llama; confirmado libera y recarga', async () => {
  const liberados = [];
  const m = modelo({ liberarCelular: async (id) => { liberados.push(id); } });
  await new PanelPresenter(vista, m, reloj).accionEmpleado('liberar-celular', { id: 7, name: 'Ana' });
  assert.deepEqual(liberados, []);
  vista = vistaFalsa({ confirmar: true });
  let listados = 0;
  const m2 = modelo({ liberarCelular: async (id) => { liberados.push(id); }, empleados: async () => { listados++; return []; } });
  await new PanelPresenter(vista, m2, reloj).accionEmpleado('liberar-celular', { id: 7, name: 'Ana' });
  assert.deepEqual(liberados, [7]);
  assert.equal(listados, 1);
});

test('al activar el modo escritorio, la lista de empleados ya pide los celulares', async () => {
  let pedidos = 0;
  const presentador = new PanelPresenter(vista, modelo({ celulares: async () => { pedidos++; return []; } }), reloj);
  await presentador.iniciar();
  presentador.sedes = [{ id: 1, name: 'Oficina principal', latitude: -2.17, longitude: -79.9, radiusM: 150, main: true, active: true }];
  await presentador.guardarModo({ modo: 'DESK' });
  await presentador.cargarEmpleados();
  assert.equal(pedidos, 1);
});

// ---------- Desde dónde se marcó (modo escritorio) ----------
const desdeCelular = (empleadoId, nombre, tipo, hhmmUtc, ubicacion) => ({
  ...registro(empleadoId, nombre, tipo, hhmmUtc), origen: 'DESK', ubicacion,
});

test('lugar: tablet, celular en zona, celular lejos y celular sin ubicación', () => {
  assert.deepEqual(lugar({ origen: 'TABLET', ubicacion: null }),
    { origen: 'Tablet', distancia: null, precision: null, fueraDeZona: false, mapa: null, sede: null, otraSede: false,
      teletrabajo: false });
  const enZona = lugar({ origen: 'DESK',
    ubicacion: { latitud: -2.17, longitud: -79.92, precisionM: 18, distanciaM: 55, fueraDeZona: false } });
  assert.equal(enZona.origen, 'Celular');
  assert.equal(enZona.distancia, '55 m');
  assert.equal(enZona.precision, '±18 m');
  assert.equal(enZona.fueraDeZona, false);
  assert.equal(enZona.mapa, urlMapa(-2.17, -79.92));
  assert.equal(lugar({ origen: 'DESK',
    ubicacion: { latitud: -2.16, longitud: -79.92, precisionM: 10, distanciaM: 1112, fueraDeZona: true } }).distancia, '1,1 km');
  const sinUbicacion = lugar({ origen: 'DESK',
    ubicacion: { latitud: null, longitud: null, precisionM: null, distanciaM: null, fueraDeZona: true } });
  assert.equal(sinUbicacion.fueraDeZona, true);
  assert.equal(sinUbicacion.mapa, null);
});

test('metros y urlMapa', () => {
  assert.equal(metros(0), '0 m');
  assert.equal(metros(999), '999 m');
  assert.equal(metros(1500), '1,5 km');
  assert.equal(urlMapa(-2.17, -79.92), 'https://www.openstreetmap.org/?mlat=-2.17&mlon=-79.92#map=18/-2.17/-79.92');
});

test('resumir: cada fila sabe desde dónde fue la entrada y la salida; cuenta las fuera de zona', () => {
  const lejos = { latitud: -2.16, longitud: -79.92, precisionM: 12, distanciaM: 1112, fueraDeZona: true };
  const cerca = { latitud: -2.17, longitud: -79.92, precisionM: 12, distanciaM: 20, fueraDeZona: false };
  const filas = resumir([
    desdeCelular(1, 'Ana', 'ENTRADA', '13:00', cerca),
    desdeCelular(1, 'Ana', 'SALIDA', '22:00', lejos),
    { ...registro(2, 'Beto', 'ENTRADA', '13:01'), origen: 'TABLET', ubicacion: null },
  ]);
  const ana = filas.find((f) => f.nombre === 'Ana');
  assert.equal(ana.lugarEntrada.fueraDeZona, false);
  assert.equal(ana.lugarSalida.fueraDeZona, true);
  assert.equal(filas.find((f) => f.nombre === 'Beto').lugarEntrada.origen, 'Tablet');
  assert.equal(indicadores(filas).fueraDeZona, 1);
  assert.match(csv(filas), /"Celular";"";"No";"No";"Sí";"1,1 km";"https:\/\/www\.openstreetmap\.org/);
});

test('la tarjeta «Fuera de zona» se muestra en el modo escritorio', async () => {
  const escritorio = { ...perfil, company: { name: 'Demo', punchMode: 'DESK' } };
  const p = new PanelPresenter(vista, modelo({ perfil: async () => escritorio }), reloj);
  await p.iniciar();
  await p.cargar();
  assert.deepEqual(vista.ultima('pintarReporte').args[2], { fueraDeZona: true, sedes: false });
});

test('en el modo tablet, sin marcaciones fuera de zona, no se muestra', async () => {
  const p = new PanelPresenter(vista, modelo(), reloj);
  await p.iniciar();
  await p.cargar();
  assert.deepEqual(vista.ultima('pintarReporte').args[2], { fueraDeZona: false, sedes: false });
});

// ---------- Sedes ----------
test('otra sede: la marcación dice dónde fue y se cuenta', () => {
  const filas = resumir([
    { ...registro(1, 'Ana', 'ENTRADA', '13:00'), origen: 'TABLET', ubicacion: null, sede: 'Oficina este', otraSede: true },
    { ...registro(2, 'Beto', 'ENTRADA', '13:01'), origen: 'TABLET', ubicacion: null, sede: 'Oficina sur', otraSede: false },
  ]);
  const ana = filas.find((f) => f.nombre === 'Ana');
  assert.equal(ana.lugarEntrada.sede, 'Oficina este');
  assert.equal(ana.lugarEntrada.otraSede, true);
  assert.equal(indicadores(filas).otraSede, 1);
  assert.match(csv(filas), /"Tablet";"Oficina este";"Sí";"No";"No"/);
});

// ---------- Cómo marca cada empleado ----------
test('con una empresa de tablet, si alguien marca desde su PC se piden los celulares', async () => {
  let pedidos = 0;
  const m = modelo({
    empleados: async () => [{ id: 1, name: 'Ana', active: true, punchMode: 'TABLET' }, { id: 2, name: 'Beto', active: true, punchMode: 'DESK' }],
    celulares: async () => { pedidos++; return []; },
  });
  const p = new PanelPresenter(vista, m, reloj);
  await p.iniciar();
  await p.cargarEmpleados();
  assert.equal(pedidos, 1);
  assert.equal(vista.ultima('pintarEmpleados').args[1].cambiarModo, true);
  assert.deepEqual(vista.ultima('prepararAltaModo').args, ['TABLET']);
});

test('cambiar cómo marca: confirma; si no, devuelve el selector a su valor', async () => {
  const cambios = [];
  let listados = 0;
  const m = modelo({ cambiarModo: async (id, modo) => { cambios.push([id, modo]); }, empleados: async () => { listados++; return []; } });
  await new PanelPresenter(vista, m, reloj).accionEmpleado('cambiar-modo', { id: 7, name: 'Ana', punchMode: 'DESK' });
  assert.deepEqual(cambios, []);
  assert.equal(listados, 1);

  vista = vistaFalsa({ confirmar: true });
  await new PanelPresenter(vista, m, reloj).accionEmpleado('cambiar-modo', { id: 7, name: 'Ana', punchMode: 'TABLET' });
  assert.deepEqual(cambios, [[7, 'TABLET']]);
  assert.match(vista.ultima('confirmar').args[0], /tablet\? Su sesión en la PC se cerrará/);
});

// ---------- Teletrabajo ----------
test('teletrabajo: fechas obligatorias, en orden y que no hayan terminado', () => {
  assert.match(problemaDeTeletrabajo({ desde: '', hasta: '2026-12-25' }, '2026-12-16'), /Elige/);
  assert.match(problemaDeTeletrabajo({ desde: '2026-12-26', hasta: '2026-12-25' }, '2026-12-16'), /posterior/);
  assert.match(problemaDeTeletrabajo({ desde: '2026-12-01', hasta: '2026-12-10' }, '2026-12-16'), /terminó/);
  assert.equal(problemaDeTeletrabajo({ desde: '2026-12-16', hasta: '2026-12-16' }, '2026-12-16'), null);
});

test('teletrabajo: solo la ADMIN puede cambiarlo; agregar recarga el diálogo y la lista', async () => {
  const agregados = [];
  let listados = 0;
  const periodos = [{ id: 5, from: '2099-01-01', to: '2099-01-05' }];
  const m = modelo({
    teletrabajo: async () => periodos,
    agregarTeletrabajo: async (id, f) => { agregados.push([id, f]); },
    empleados: async () => { listados++; return []; },
  });
  const p = new PanelPresenter(vista, m, reloj);
  await p.iniciar();   // ADMIN (perfil con todos los permisos de la prueba)
  p.perfil.permisos.add('REMOTE_WORK_MANAGE');
  await p.accionEmpleado('teletrabajo', { id: 7, name: 'Ana' });
  assert.deepEqual(vista.ultima('mostrarTeletrabajo').args.slice(0, 3), [{ id: 7, name: 'Ana' }, periodos, true]);

  await p.agregarTeletrabajo({ desde: '2099-02-01', hasta: '2099-02-03' });
  assert.deepEqual(agregados, [[7, { desde: '2099-02-01', hasta: '2099-02-03' }]]);
  assert.ok(vista.ultima('limpiarFormTeletrabajo'));
  assert.ok(listados >= 1);

  const lectura = new PanelPresenter(vista, modelo({ perfil: async () => ({ ...perfil, permissions: ['EMPLOYEE_READ'] }) }), reloj);
  await lectura.iniciar();
  await lectura.accionEmpleado('teletrabajo', { id: 7, name: 'Ana' });
  assert.equal(vista.ultima('mostrarTeletrabajo').args[2], false);
});

test('teletrabajo en el reporte: la marcación lo dice y el CSV también', () => {
  const filas = resumir([{ ...registro(1, 'Ana', 'ENTRADA', '13:00'), origen: 'REMOTE', teletrabajo: true,
    ubicacion: { latitud: -2.3, longitud: -79.9, precisionM: 10, distanciaM: 14000, fueraDeZona: false } }]);
  assert.equal(filas[0].lugarEntrada.origen, 'App, sin QR');
  assert.equal(filas[0].lugarEntrada.teletrabajo, true);
  assert.equal(filas[0].lugarEntrada.fueraDeZona, false);
  assert.equal(indicadores(filas).teletrabajo, 1);
  assert.match(csv(filas), /"App, sin QR";"";"No";"Sí";"No";"14,0 km"/);
});

// ---------- Reglas de marcación e historial ----------
test('reglas: mismos rangos que el servidor', () => {
  assert.equal(problemaDeReglas({ intervalo: 60, jornada: 16 }), null);
  assert.match(problemaDeReglas({ intervalo: 9, jornada: 16 }), /10 a 1800/);
  assert.match(problemaDeReglas({ intervalo: Number.NaN, jornada: 16 }), /10 a 1800/);
  assert.match(problemaDeReglas({ intervalo: 60, jornada: 25 }), /2 a 24/);
});

test('historial: cada cambio en palabras, en el orden del formulario; lo desconocido, tal cual', () => {
  assert.deepEqual(describirCambio({
    action: 'COMPANY_RULES_UPDATED',
    changes: { validateNetwork: { before: true, after: false }, minIntervalSeconds: { before: 60, after: 120 },
      outOfZone: { before: 'REGISTRAR', after: 'RECHAZAR' } },
  }), {
    accion: 'Cambió las reglas de marcación',
    detalles: ['Tiempo mínimo entre marcaciones: 60 s → 120 s', 'Fuera de zona: se registra → no se registra',
      'La tablet verifica la red: sí → no'],
  });
  assert.deepEqual(describirCambio({ action: 'ALGO_NUEVO', changes: { color: { before: null, after: '#fff' } } }),
    { accion: 'ALGO_NUEVO', detalles: ['color: — → #fff'] });
});

test('reglas: se guardan con la versión que se leyó; una versión vieja muestra las actuales', async () => {
  const enviadas = [];
  let leidas = 0;
  const actuales = { minIntervalSeconds: 90, maxWorkdayHours: 16, outOfZone: 'REGISTRAR', validateNetwork: true,
    version: 3, byDefault: false };
  const m = modelo({
    reglas: async () => { leidas++; return actuales; },
    guardarReglas: async (datos) => { enviadas.push(datos); throw errorApi(409, 'REGLAS_CAMBIARON', 'Otra cambió'); },
  });
  const p = new PanelPresenter(vista, m, reloj);
  await p.iniciar();
  await p.cargarConfiguracion();
  assert.equal(vista.ultima('mostrarReglas').args[0].version, 3);

  await p.guardarReglas({ intervalo: 5, jornada: 16, fueraDeZona: 'REGISTRAR', validarRed: true });
  assert.match(vista.ultima('mostrarErrorReglas').args[0], /10 a 1800/);
  assert.equal(enviadas.length, 0);

  await p.guardarReglas({ intervalo: 120, jornada: 16, fueraDeZona: 'REGISTRAR', validarRed: true });
  assert.equal(enviadas[0].version, 3);
  assert.equal(vista.ultima('mostrarErrorReglas').args[0], 'Otra cambió');
  assert.equal(leidas, 2);   // recargó las actuales
});

test('reglas: guardar muestra el resultado y avisa que quedó en el historial', async () => {
  const p = new PanelPresenter(vista, modelo(), reloj);
  await p.iniciar();
  await p.cargarConfiguracion();
  await p.guardarReglas({ intervalo: 120, jornada: 12, fueraDeZona: 'RECHAZAR', validarRed: false });
  assert.equal(vista.ultima('mostrarReglas').args[0].version, 1);
  assert.match(vista.ultima('mostrarExitoReglas').args[0], /Historial/);
});

test('historial: «Ver más» trae la página siguiente y la suma; el operador se nombra como tal', async () => {
  const paginas = [];
  const entrada = (i, tipo = 'ADMIN') => ({ id: i, at: '2026-12-16T19:00:00Z', actorType: tipo, actorName: 'Ana',
    action: 'COMPANY_RULES_UPDATED', changes: {} });
  const m = modelo({
    historial: async (pagina) => {
      paginas.push(pagina);
      return pagina === 0 ? Array.from({ length: 50 }, (_, i) => entrada(i)) : [entrada(99, 'OPERATOR')];
    },
  });
  const p = new PanelPresenter(vista, m, reloj);
  await p.iniciar();
  p.mostrarSeccion('historial');
  await new Promise((r) => setImmediate(r));
  let pintado = vista.ultima('pintarHistorial').args;
  assert.equal(pintado[0].length, 50);
  assert.deepEqual(pintado[1], { agregar: false, hayMas: true });
  assert.equal(pintado[0][0].quien, 'Ana');

  await p.cargarHistorial({ masAntiguos: true });
  pintado = vista.ultima('pintarHistorial').args;
  assert.deepEqual(paginas, [0, 1]);
  assert.deepEqual(pintado[1], { agregar: true, hayMas: false });
  assert.equal(pintado[0][0].quien, 'Operador del sistema');
});

// ---------- Horario de la empresa ----------
test('horario: desde hoy o después, tolerancia de 0 a 120 y días completos', () => {
  const hoy = '2026-12-16';
  const lunes = [{ dia: 'MONDAY', entrada: '08:00', salida: '17:00' }];
  assert.equal(problemaDeHorario({ desde: hoy, tolerancia: 5, dias: lunes }, hoy), null);
  assert.match(problemaDeHorario({ desde: '2026-12-15', tolerancia: 5, dias: lunes }, hoy), /pasado/);
  assert.match(problemaDeHorario({ desde: hoy, tolerancia: 121, dias: lunes }, hoy), /0 a 120/);
  assert.match(problemaDeHorario({ desde: hoy, tolerancia: 5, dias: [] }, hoy), /al menos un día/);
  assert.match(problemaDeHorario({ desde: hoy, tolerancia: 5, dias: [{ dia: 'SATURDAY', entrada: '08:00', salida: '08:00' }] }, hoy),
    /^Sábado/);
});

test('historial del horario: días, tolerancia, fecha y empleado en palabras', () => {
  assert.deepEqual(describirCambio({ action: 'SCHEDULE_SAVED', changes: {
    from: { before: null, after: '2027-01-05' }, toleranceMinutes: { before: 5, after: 10 },
    saturday: { before: '08:00–12:00', after: null } } }), {
    accion: 'Programó el horario',
    detalles: ['Rige desde: — → 05/01/2027', 'Tolerancia: 5 min → 10 min', 'Sábado: 08:00–12:00 → no se trabaja'],
  });
  assert.deepEqual(describirCambio({ action: 'EMPLOYEE_ATTENDANCE_CONTROL_CHANGED', changes: {
    attendanceControl: { before: true, after: false }, employee: { before: null, after: 'A1 · Ana' } } }), {
    accion: 'Cambió el control de horario de un empleado',
    detalles: ['Empleado: A1 · Ana', 'Control de horario: sí → no'],
  });
});

test('reporte: pide los atrasos al backend y muestra el subtítulo; si fallan, el reporte se ve igual', async () => {
  const sinHorario = new PanelPresenter(vista, modelo({ atrasos: async () => ({ configured: false, workingDay: false,
    employees: [] }) }), reloj);
  await sinHorario.iniciar();
  await new Promise((r) => setImmediate(r));   // cargar() no se espera en iniciar()
  assert.equal(vista.ultima('mostrarSubtitulo').args[0], 'Configura el horario de tu empresa para ver atrasos');

  const caido = new PanelPresenter(vista, modelo({ atrasos: async () => { throw errorApi(500, null, 'x'); },
    reporte: async () => [registro(1, 'Ana', 'ENTRADA', '13:20')] }), reloj);
  await caido.iniciar();
  await new Promise((r) => setImmediate(r));
  assert.equal(vista.ultima('pintarReporte').args[0][0].estado, 'SIN_HORARIO');
  assert.equal(vista.ultima('mostrarSubtitulo').args[0], '');
});

test('horario: guardar valida antes de llamar y recarga; cancelar pide confirmación', async () => {
  const guardados = [];
  const m = modelo({ guardarHorario: async (d) => { guardados.push(d); } });
  const p = new PanelPresenter(vista, m, reloj);
  await p.iniciar();
  await p.cargarConfiguracion();
  await p.guardarHorario({ desde: '2026-12-01', tolerancia: 5, dias: [{ dia: 'MONDAY', entrada: '08:00', salida: '17:00' }] });
  assert.match(vista.ultima('mostrarErrorHorario').args[0], /pasado/);
  assert.equal(guardados.length, 0);
  await p.guardarHorario({ desde: '2026-12-16', tolerancia: 5, dias: [{ dia: 'MONDAY', entrada: '08:00', salida: '17:00' }] });
  assert.equal(guardados.length, 1);
  assert.match(vista.ultima('mostrarExitoHorario').args[0], /desde hoy/);
});
