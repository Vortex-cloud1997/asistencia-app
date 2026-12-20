import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';
import {
  consultaHistorial, describirCambio, diaDeFeriado, duracion, problemaDeCorreccionPeriodo, problemaDeFeriado,
  problemaDeMarcaManual, problemaDePermiso, filtrarEmpleados, periodoLaboral, problemaDeFiltroHistorial,
  problemaDeHorario,
  problemaDeReglas, problemaDeSede, problemaDeTeletrabajo,
  nombreVersionAviso, problemaDeAviso, textoAcuseAviso,
} from '../../main/resources/META-INF/resources/js/panel/model.js';
import { PanelPresenter, conCelular, confirmacionAviso } from '../../main/resources/META-INF/resources/js/panel/presenter.js';
import {
  coincide, csv, csvMarcas, csvPeriodo, filaDeMarca, filtrarFilas, horasYMinutos, iniciales, indicadores,
  MARCAS_EN_PANTALLA, periodoPredefinido,
  problemaDePeriodo, lugar, metros, ordenarPorAtraso, resumir, subtitulo, urlMapa,
} from '../../main/resources/META-INF/resources/js/panel/reporte.js';
import { hoyIso, sumarDias } from '../../main/resources/META-INF/resources/js/shared/tiempo.js';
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
  assert.equal(subtitulo(atrasosDelDia({})), 'Entrada a las 08:00, con 5 min de gracia');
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
  assert.deepEqual(indicadores(filas), { presentes: 2, aTiempo: 1, atrasos: 1, salieron: 1, otraSede: 0, teletrabajo: 0, fueraDeZona: 0, sinMarcar: 0 });
});

test('csv: separador «;», comillas escapadas y horas locales', () => {
  const contenido = csv(resumir([registro(1, 'Ana "la jefa"', 'ENTRADA', '13:20')], atrasosDelDia({ 1: 20 })));
  const [cabecera, fila] = contenido.split('\r\n');
  assert.ok(cabecera.startsWith('"Empleado";"Entrada";"Salida";"Marcas del día";"Atraso (min)";"Origen entrada"'));
  assert.equal(fila, '"Ana ""la jefa""";"08:20";"";"1";"20";"Tablet";"";"No";"No";"No";"";"";"";"";"";"";"";""');
  assert.doesNotMatch(cabecera, /Mapa/);
});

test('csv del día: «Marcas del día» cuenta todas, también las del almuerzo', () => {
  // registro() recibe la hora en UTC: 13:00 es 08:00 en Ecuador
  const filas = resumir([registro(1, 'Ana', 'ENTRADA', '13:00'), registro(1, 'Ana', 'SALIDA', '18:00'),
    registro(1, 'Ana', 'ENTRADA', '19:00'), registro(1, 'Ana', 'SALIDA', '22:00')], atrasosDelDia({ 1: 0 }));
  assert.equal(filas[0].marcas, 4);
  assert.match(csv(filas).split('\r\n')[1], /^"Ana";"08:00";"17:00";"4";/);
});

// ---------- Presentador ----------
let vista;
const reloj = { cada: () => 1, parar: () => {} };
const perfil = { name: 'Contadora', email: 'conta@demo.test', company: { name: 'Demo' },
  permissions: ['ADMIN_MANAGE', 'AUDIT_READ', 'COMPANY_SETTINGS', 'EMPLOYEE_READ', 'EMPLOYEE_WRITE', 'LEAVE_MANAGE',
    'PHOTO_READ', 'PIN_RESET', 'PUNCH_CORRECT', 'REPORT_READ'] };
const lectura = { ...perfil, permissions: ['AUDIT_READ', 'EMPLOYEE_READ', 'PHOTO_READ', 'REPORT_READ'] };

const AVISO_BASE = { version: 'base-1', number: 1, byDefault: true, text: 'Hola {empresa}', contact: null,
  retentionDays: 90, preview: 'Hola Demo', publishedAt: null, defaultContact: 'Recursos Humanos de Demo' };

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
    marcaciones: async () => [],
    corregirPeriodo: async () => [],
    aviso: async () => AVISO_BASE,
    avisoDeEmpleado: async () => ({ acceptedVersion: null, acceptedAt: null, upToDate: false, currentVersion: 'base-1' }),
    marcasDelDia: async () => [],
    agregarMarcaManual: async () => ({ id: 1 }),
    anularMarca: async () => null,
    vincularEmpleado: async () => null,
    permisos: async () => [],
    registrarPermiso: async () => ({ id: 1 }),
    anularPermiso: async () => null,
    feriados: async (anio) => ({ year: anio, holidays: [], templateAvailable: false }),
    guardarFeriado: async () => ({ id: 1 }),
    quitarFeriado: async () => null,
    importarFeriados: async () => ({ added: 0, skipped: 0 }),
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
      cambiarSede: false, cambiarModo: false, teletrabajo: true, controlHorario: false, corregirMarcas: false });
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
  assert.match(vista.ultima('mostrarExitoConfiguracion').args[0], /nuevos marcarán desde su computadora/);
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
      teletrabajo: false, borrada: false });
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
  assert.match(csv(filas), /"Celular";"";"No";"No";"Sí";"1,1 km";/);
  assert.doesNotMatch(csv(filas), /openstreetmap/);   // la ubicación no sale del panel
});

test('la tarjeta «Fuera de zona» se muestra en el modo escritorio', async () => {
  const escritorio = { ...perfil, company: { name: 'Demo', punchMode: 'DESK' } };
  const p = new PanelPresenter(vista, modelo({ perfil: async () => escritorio }), reloj);
  await p.iniciar();
  await p.cargar();
  assert.deepEqual(vista.ultima('pintarReporte').args[2],
    { fueraDeZona: true, sedes: false, sinMarcar: true, noLaborable: false, filtro: { texto: '', estado: null }, total: 0 });
});

test('en el modo tablet, sin marcaciones fuera de zona, no se muestra', async () => {
  const p = new PanelPresenter(vista, modelo(), reloj);
  await p.iniciar();
  await p.cargar();
  assert.deepEqual(vista.ultima('pintarReporte').args[2],
    { fueraDeZona: false, sedes: false, sinMarcar: true, noLaborable: false, filtro: { texto: '', estado: null }, total: 0 });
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
  assert.match(vista.ultima('confirmar').args[0], /tablet de la entrada\? Su sesión en la computadora se cerrará/);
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
    detalles: ['Espera mínima entre marcaciones: 1 min → 2 min', 'Fuera de zona: se registra → no se registra',
      'La tablet verifica la red: sí → no'],
  });
  assert.deepEqual(describirCambio({ action: 'ALGO_NUEVO', changes: { color: { before: null, after: '#fff' } } }),
    { accion: 'ALGO_NUEVO', detalles: ['color: — → #fff'] });
});

test('baja: pide su último día (hasta hoy, desde su ingreso) y lo envía; cancelar no hace nada', async () => {
  const bajas = [];
  const m = modelo({ darDeBaja: async (id, fecha) => { bajas.push([id, fecha]); } });
  const v = vistaFalsa({ confirmarConFecha: null });
  const p = new PanelPresenter(v, m, reloj);
  await p.iniciar();
  await p.accionEmpleado('dar-de-baja', { id: 7, name: 'Ana', employedSince: '2026-01-05' });
  assert.equal(bajas.length, 0);   // canceló
  const [, , peligro, fecha] = v.ultima('confirmarConFecha').args;
  assert.equal(peligro, true);
  assert.equal(fecha.min, '2026-01-05');
  assert.equal(fecha.max, fecha.valor);   // no puede ser futura: el máximo es hoy

  const v2 = vistaFalsa({ confirmarConFecha: Promise.resolve('2026-12-10') });
  const p2 = new PanelPresenter(v2, m, reloj);
  await p2.iniciar();
  await p2.accionEmpleado('dar-de-baja', { id: 7, name: 'Ana', employedSince: '2026-01-05' });
  assert.deepEqual(bajas, [[7, '2026-12-10']]);
  assert.match(v2.ultima('mostrarExito').args[0], /Ana quedó de baja/);
});

test('reingreso: pide su primer día de vuelta (desde su baja) y lo envía', async () => {
  const reingresos = [];
  const m = modelo({ reactivar: async (id, fecha) => { reingresos.push([id, fecha]); } });
  const v = vistaFalsa({ confirmarConFecha: Promise.resolve('2027-02-01') });
  const p = new PanelPresenter(v, m, reloj);
  await p.iniciar();
  await p.accionEmpleado('reactivar', { id: 7, name: 'Ana', leftOn: '2026-12-31' });
  assert.equal(v.ultima('confirmarConFecha').args[3].min, '2026-12-31');
  assert.deepEqual(reingresos, [[7, '2027-02-01']]);
});

test('ficha: el historial laboral se pide al abrirla; si falla, la ficha sigue', async () => {
  const m = modelo({ historialLaboral: async () => [{ from: '2026-01-05', to: '2026-03-20' }, { from: '2026-06-01', to: null }] });
  const v = vistaFalsa();
  const p = new PanelPresenter(v, m, reloj);
  await p.iniciar();
  await p.accionEmpleado('historial-laboral', { id: 7 });
  assert.equal(v.ultima('mostrarHistorialLaboral').args[0].length, 2);
  const p2 = new PanelPresenter(v, modelo({ historialLaboral: async () => { throw errorApi(500, 'X', 'falló'); } }), reloj);
  await p2.iniciar();
  await p2.accionEmpleado('historial-laboral', { id: 7 });
  assert.deepEqual(v.ultima('mostrarHistorialLaboral').args[0], []);
});

test('corregir un período: inicio en rango; el fin solo si ya terminó, no futuro ni antes del inicio', () => {
  const hoy = '2026-12-19';
  assert.equal(problemaDeCorreccionPeriodo({ desde: '2026-12-01', hasta: null, abierto: true }, hoy), null);
  assert.match(problemaDeCorreccionPeriodo({ desde: '', abierto: true }, hoy), /inicio/);
  assert.match(problemaDeCorreccionPeriodo({ desde: '2025-12-17', abierto: true }, hoy), /366 días/);
  assert.equal(problemaDeCorreccionPeriodo({ desde: '2026-11-01', hasta: '2026-11-30', abierto: false }, hoy), null);
  assert.match(problemaDeCorreccionPeriodo({ desde: '2026-11-01', hasta: '', abierto: false }, hoy), /fin/);
  assert.match(problemaDeCorreccionPeriodo({ desde: '2026-11-10', hasta: '2026-11-01', abierto: false }, hoy),
    /posterior/);
  assert.match(problemaDeCorreccionPeriodo({ desde: '2026-11-01', hasta: '2026-12-20', abierto: false }, hoy),
    /futura/);
});

test('corregir un período: la ADMIN ve «Corregir»; avisa desde qué día se recalcula y recarga el historial', async () => {
  const pedidos = [];
  let historial = [{ id: 3, from: '2026-12-10', to: null }];
  const v = vistaFalsa({ confirmar: Promise.resolve(true) });
  const p = new PanelPresenter(v, modelo({
    historialLaboral: async () => historial,
    corregirPeriodo: async (id, periodoId, fechas) => {
      pedidos.push([id, periodoId, fechas]);
      historial = [{ id: 3, from: fechas.desde, to: null }];
      return historial;
    },
  }), reloj);
  await p.iniciar();
  await p.accionEmpleado('historial-laboral', { id: 7 });
  assert.deepEqual(v.ultima('mostrarHistorialLaboral').args[1], { corregir: true });

  // Mismas fechas: no se pide nada
  await p.corregirPeriodo({ id: 3, from: '2026-12-10', to: null }, { desde: '2026-12-10', hasta: null });
  assert.deepEqual(pedidos, []);
  assert.match(v.ultima('mostrarErrorEmpleados').args[0], /no hay nada que corregir/);

  await p.corregirPeriodo({ id: 3, from: '2026-12-10', to: null }, { desde: '2026-12-01', hasta: null });
  assert.match(v.ultima('confirmar').args[0], /desde el 01\/12\/2026 se recalculan/);
  assert.deepEqual(pedidos, [[7, 3, { desde: '2026-12-01', hasta: null }]]);
  assert.equal(v.ultima('mostrarHistorialLaboral').args[0][0].from, '2026-12-01');
  assert.match(v.ultima('mostrarExito').args[0], /corregidas/);

  // Si no confirma, no se pide
  const v2 = vistaFalsa({ confirmar: Promise.resolve(false) });
  const p2 = new PanelPresenter(v2, modelo({ corregirPeriodo: async (...a) => { pedidos.push(a); } }), reloj);
  await p2.iniciar();
  await p2.accionEmpleado('historial-laboral', { id: 7 });
  await p2.corregirPeriodo({ id: 3, from: '2026-12-10', to: null }, { desde: '2026-12-05', hasta: null });
  assert.equal(pedidos.length, 1);
});

test('historial: la corrección de un período dice el inicio y el fin, antes y después', () => {
  assert.deepEqual(describirCambio({ action: 'EMPLOYMENT_PERIOD_CORRECTED', changes: {
    employee: { before: null, after: 'A1 · Ana' },
    startDate: { before: '2026-12-10', after: '2026-12-01' } } }).detalles,
  ['Empleado: A1 · Ana', 'Inicio: 10/12/2026 → 01/12/2026']);
});

test('feriados: mismas reglas que el servidor y el día de la semana correcto', () => {
  assert.equal(problemaDeFeriado({ fecha: '2027-11-02', nombre: 'Independencia de Cuenca' }), null);
  assert.match(problemaDeFeriado({ fecha: '', nombre: 'X' }), /fecha/);
  assert.match(problemaDeFeriado({ fecha: '2027-11-02', nombre: '   ' }), /nombre/);
  assert.match(problemaDeFeriado({ fecha: '2027-11-02', nombre: 'x'.repeat(81) }), /80/);
  assert.equal(diaDeFeriado('2027-01-01'), 'Viernes 01/01/2027');
  assert.equal(diaDeFeriado('2027-12-25'), 'Sábado 25/12/2027');
});

test('feriados: al entrar a Configuración se ven los del año actual; solo la ADMIN edita', async () => {
  const pedidos = [];
  const v = vistaFalsa();
  const p = new PanelPresenter(v, modelo({ feriados: async (anio) => { pedidos.push(anio);
    return { year: anio, holidays: [], templateAvailable: true }; } }), reloj);
  await p.iniciar();
  await p.cargarConfiguracion();
  assert.equal(pedidos[0], Number(hoyIso().slice(0, 4)));
  assert.deepEqual(v.ultima('pintarFeriados').args[1], { editable: true });

  await p.cambiarAnioFeriados(1);
  assert.equal(pedidos.at(-1), pedidos[0] + 1);

  const v2 = vistaFalsa();
  const p2 = new PanelPresenter(v2, modelo({ perfil: async () => lectura }), reloj);
  await p2.iniciar();
  await p2.cargarFeriados();
  assert.deepEqual(v2.ultima('pintarFeriados').args[1], { editable: false });
});

test('feriados: guardar valida, envía el nombre limpio y muestra el año donde quedó', async () => {
  const guardados = [];
  const anios = [];
  const v = vistaFalsa();
  const p = new PanelPresenter(v, modelo({
    guardarFeriado: async (datos) => { guardados.push(datos); return { id: 9 }; },
    feriados: async (anio) => { anios.push(anio); return { year: anio, holidays: [], templateAvailable: false }; },
  }), reloj);
  await p.iniciar();
  await p.guardarFeriado({ id: null, fecha: '', nombre: 'Fiesta' });
  assert.equal(guardados.length, 0);
  assert.match(v.ultima('mostrarErrorFeriados').args[0], /fecha/);

  await p.guardarFeriado({ id: null, fecha: '2028-04-12', nombre: '  Fundación de Cuenca ' });
  assert.deepEqual(guardados[0], { id: null, fecha: '2028-04-12', nombre: 'Fundación de Cuenca' });
  assert.equal(anios.at(-1), 2028);
  assert.match(v.ultima('mostrarExito').args[0], /nadie queda ausente/);
});

test('feriados: cargar los nacionales dice cuántos se agregaron; quitar pide confirmación', async () => {
  const v = vistaFalsa({ confirmar: Promise.resolve(false) });
  const quitados = [];
  const p = new PanelPresenter(v, modelo({
    importarFeriados: async () => ({ added: 9, skipped: 2 }),
    quitarFeriado: async (id) => { quitados.push(id); },
  }), reloj);
  await p.iniciar();
  await p.importarFeriados();
  assert.match(v.ultima('mostrarExito').args[0], /9 feriados nacionales \(2 ya estaban\)/);
  await p.quitarFeriado({ id: 4, name: 'Carnaval' });
  assert.deepEqual(quitados, []);   // canceló
});

test('permisos: mismas reglas que el servidor', () => {
  const ok = { tipo: 'VACACIONES', desde: '2027-01-11', hasta: '2027-01-22', nota: '' };
  assert.equal(problemaDePermiso(ok), null);
  assert.match(problemaDePermiso({ ...ok, tipo: '' }), /tipo/);
  assert.match(problemaDePermiso({ ...ok, hasta: '2027-01-10' }), /posterior/);
  assert.match(problemaDePermiso({ ...ok, hasta: '2028-01-12' }), /un año/);
  assert.match(problemaDePermiso({ ...ok, nota: 'x'.repeat(201) }), /200/);
});

test('permisos: se ven al abrir la ficha; solo la ADMIN registra; registrar recarga la lista', async () => {
  const registrados = [];
  let pedidos = 0;
  const v = vistaFalsa();
  const p = new PanelPresenter(v, modelo({
    permisos: async () => { pedidos++; return [{ id: 3, type: 'VACACIONES', from: '2027-01-11', to: '2027-01-22', status: 'APROBADO' }]; },
    registrarPermiso: async (id, datos) => { registrados.push([id, datos]); return { id: 4 }; },
  }), reloj);
  await p.iniciar();
  await p.accionEmpleado('permisos', { id: 7, name: 'Ana' });
  assert.equal(v.ultima('mostrarPermisos').args[2], true);

  await p.registrarPermiso({ tipo: 'VACACIONES', desde: '2027-02-01', hasta: '2027-01-01', nota: '' });
  assert.equal(registrados.length, 0);   // fechas al revés: no se envía

  const datos = { tipo: 'PERMISO_MEDICO', desde: '2027-02-01', hasta: '2027-02-03', nota: '' };
  await p.registrarPermiso(datos);
  assert.deepEqual(registrados, [[7, datos]]);
  assert.equal(pedidos, 2);

  const v2 = vistaFalsa();
  const p2 = new PanelPresenter(v2, modelo({ perfil: async () => lectura }), reloj);
  await p2.iniciar();
  await p2.accionEmpleado('permisos', { id: 7 });
  assert.equal(v2.ultima('mostrarPermisos').args[2], false);
});

test('historial: un permiso muestra su tipo y sus fechas, sin la observación', () => {
  assert.deepEqual(describirCambio({ action: 'LEAVE_CREATED', changes: {
    employee: { before: null, after: 'A1 · Ana' }, leaveType: { before: null, after: 'VACACIONES' },
    from: { before: null, after: '2027-01-11' }, to: { before: null, after: '2027-01-22' } } }).detalles,
  ['Empleado: A1 · Ana', 'Tipo: Vacaciones', 'Desde: 11/01/2027', 'Hasta: 22/01/2027']);
});

test('marca manual: un día del mes en curso hasta hoy, con hora, tipo y motivo', () => {
  const hoy = '2026-12-18';
  const ok = { dia: '2026-12-17', hora: '17:00', tipo: 'SALIDA', motivo: 'OLVIDO', nota: '' };
  assert.equal(problemaDeMarcaManual(ok, hoy), null);
  assert.match(problemaDeMarcaManual({ ...ok, dia: '2026-11-30' }, hoy), /mes en curso/);
  assert.match(problemaDeMarcaManual({ ...ok, dia: '2026-12-19' }, hoy), /mes en curso/);
  assert.match(problemaDeMarcaManual({ ...ok, hora: '' }, hoy), /hora/);
  assert.match(problemaDeMarcaManual({ ...ok, motivo: '' }, hoy), /motivo/);
});

test('correcciones: al abrir la ficha se ven las de hoy; agregar recarga; anular pide motivo y cancelar no hace nada', async () => {
  const pedidos = [];
  const agregadas = [];
  const anuladas = [];
  const v = vistaFalsa({ confirmarConOpcion: null });
  const p = new PanelPresenter(v, modelo({
    marcasDelDia: async (id, dia) => { pedidos.push([id, dia]); return [{ id: 5, type: 'ENTRADA', at: '2026-12-18T13:00:00Z' }]; },
    agregarMarcaManual: async (id, datos) => { agregadas.push([id, datos]); return { id: 6 }; },
    anularMarca: async (id, datos) => { anuladas.push([id, datos]); },
  }), reloj);
  await p.iniciar();
  await p.accionEmpleado('correcciones', { id: 7, name: 'Ana' });
  assert.deepEqual(pedidos[0], [7, hoyIso()]);

  const datos = { dia: hoyIso(), hora: '07:00', tipo: 'ENTRADA', motivo: 'OLVIDO', nota: '' };
  await p.agregarMarcaManual(datos);
  assert.deepEqual(agregadas, [[7, datos]]);
  assert.equal(pedidos.length, 2);

  await p.anularMarca({ id: 5, type: 'ENTRADA', at: '2026-12-18T13:00:00Z' });
  assert.deepEqual(anuladas, []);   // canceló
  const v2 = vistaFalsa({ confirmarConOpcion: Promise.resolve('MARCO_POR_ERROR') });
  const p2 = new PanelPresenter(v2, modelo({ anularMarca: async (id, d) => { anuladas.push([id, d]); } }), reloj);
  await p2.iniciar();
  await p2.accionEmpleado('correcciones', { id: 7 });
  await p2.anularMarca({ id: 5, type: 'ENTRADA', at: '2026-12-18T13:00:00Z' });
  assert.deepEqual(anuladas, [[5, { motivo: 'MARCO_POR_ERROR' }]]);
});

test('accesos al panel: se puede indicar qué empleado es cada persona', async () => {
  const vinculos = [];
  const v = vistaFalsa();
  const p = new PanelPresenter(v, modelo({
    administradoras: async () => [{ id: 2, name: 'Ana', email: 'ana@x.test', role: 'ADMIN', active: true }],
    empleados: async () => [{ id: 7, code: 'A1', name: 'Ana', active: true }, { id: 8, code: 'B1', name: 'Beto', active: false }],
    vincularEmpleado: async (id, empleado) => { vinculos.push([id, empleado]); },
  }), reloj);
  await p.iniciar();
  await p.cargarAdministradoras();
  assert.deepEqual(v.ultima('pintarAdministradoras').args[2].map((e) => e.id), [7]);   // solo activos
  await p.accionAdministradora('empleado', { id: 2, name: 'Ana' }, 7);
  assert.deepEqual(vinculos, [[2, 7]]);
  assert.match(v.ultima('mostrarExito').args[0], /no podrá corregir sus propias marcaciones/);
});

test('historial: una marca manual muestra marca, hora, motivo y si fue autocorrección', () => {
  assert.deepEqual(describirCambio({ action: 'PUNCH_ADDED_MANUAL', changes: {
    employee: { before: null, after: 'A1 · Ana' }, punchType: { before: null, after: 'SALIDA' },
    at: { before: null, after: '2026-12-17T17:00' }, reason: { before: null, after: 'OLVIDO' },
    selfCorrection: { before: null, after: true } } }).detalles,
  ['Empleado: A1 · Ana', 'Marca: Salida', 'Hora: 17/12/2026 17:00', 'Motivo: Olvidó marcar', 'Autocorrección: sí']);
});

// ---------- Marcaciones crudas ----------
const marcaCruda = (cambios = {}) => ({ id: 1, employeeId: 7, employeeCode: 'A1', employeeName: 'Ana', type: 'ENTRADA',
  at: '2026-12-16T13:03:00Z', origin: 'DESK', site: 'Matriz', otherSite: false, remoteWork: false, outOfZone: false,
  withPhoto: true, annulled: false, reason: null, selfCorrection: false, ...cambios });

test('marcaciones: una fila por marca, hora local, origen y motivo en palabras; sin coordenadas ni notas', () => {
  const motivos = { OLVIDO: 'Olvidó marcar' };
  assert.deepEqual(filaDeMarca(marcaCruda(), motivos), { id: 1, fecha: '16/12/2026', hora: '08:03', codigo: 'A1',
    empleado: 'Ana', tipo: 'Entrada', origen: 'Celular', sede: 'Matriz', otraSede: false, teletrabajo: false,
    fueraDeZona: false, foto: true, borrada: false, anulada: false, motivo: '', autocorreccion: false });
  const [cabecera, primera, manual] = csvMarcas([marcaCruda(),
    marcaCruda({ id: 2, type: 'SALIDA', at: '2026-12-16T22:10:00Z', origin: 'MANUAL', site: null, withPhoto: false,
      reason: 'OLVIDO', selfCorrection: true })], motivos).split('\r\n');
  assert.equal(cabecera, '"Fecha";"Hora";"Código";"Empleado";"Tipo";"Origen";"Sede";"Otra sede";"Teletrabajo";'
    + '"Fuera de zona";"Foto";"Motivo (manual)";"Autocorrección"');
  assert.equal(primera, '"16/12/2026";"08:03";"A1";"Ana";"Entrada";"Celular";"Matriz";"No";"No";"No";"Sí";"";""');
  assert.equal(manual, '"16/12/2026";"17:10";"A1";"Ana";"Salida";"Manual";"";"No";"No";"No";"No";"Olvidó marcar";"Sí"');
});

test('marcaciones: abre con este mes, la tabla muestra hasta 500 y el CSV trae todas', async () => {
  const pedidos = [];
  const muchas = Array.from({ length: MARCAS_EN_PANTALLA + 3 }, (_, i) => marcaCruda({ id: i + 1 }));
  const v = vistaFalsa();
  const p = new PanelPresenter(v, modelo({
    marcaciones: async (filtro) => { pedidos.push(filtro); return muchas; },
    empleados: async () => [{ id: 7, code: 'A1', name: 'Ana', active: true }],
  }), reloj);
  await p.iniciar();
  await p.cambiarVistaAsistencia('MARCAS');
  assert.deepEqual(pedidos[0], { ...periodoPredefinido('ESTE_MES', hoyIso()), empleadoId: null, sedeId: null });
  assert.equal(v.ultima('prepararFiltrosMarcas').args[0].length, 1);
  const [filas, total] = v.ultima('pintarMarcas').args;
  assert.equal(filas.length, MARCAS_EN_PANTALLA);
  assert.equal(total, MARCAS_EN_PANTALLA + 3);
  p.exportarMarcas();
  const [contenido, nombre] = v.ultima('descargarCsv').args;
  assert.equal(contenido.split('\r\n').length, MARCAS_EN_PANTALLA + 3 + 1);
  assert.match(nombre, /^marcaciones-\d{4}-\d{2}-01-a-\d{4}-\d{2}-\d{2}\.csv$/);
});

test('marcaciones: un atajo conserva el empleado elegido; más de 92 días no se pide', async () => {
  const pedidos = [];
  const v = vistaFalsa();
  const p = new PanelPresenter(v, modelo({ marcaciones: async (f) => { pedidos.push(f); return []; } }), reloj);
  await p.iniciar();
  await p.filtrarMarcas({ desde: '2026-12-01', hasta: '2026-12-18', empleadoId: '7', sedeId: null });
  await p.filtrarMarcas({ predefinido: 'ULTIMOS_7' });
  assert.equal(pedidos.at(-1).empleadoId, '7');
  assert.equal(pedidos.at(-1).hasta, hoyIso());
  const antes = pedidos.length;
  await p.filtrarMarcas({ desde: '2026-01-01', hasta: '2026-12-18', empleadoId: null, sedeId: null });
  assert.equal(pedidos.length, antes);
  assert.match(v.ultima('mostrarErrorMarcas').args[0], /92 días/);
});

test('periodo laboral en palabras', () => {
  assert.equal(periodoLaboral({ from: '2026-01-05', to: null }), '05/01/2026 – hoy');
  assert.equal(periodoLaboral({ from: '2026-01-05', to: '2026-03-20' }), '05/01/2026 – 20/03/2026');
});

test('historial: un alta muestra sus datos sin flecha; un cambio, antes → después; nunca el PIN', () => {
  assert.deepEqual(describirCambio({
    action: 'EMPLOYEE_CREATED',
    changes: { employee: { before: null, after: 'A1 · Ana' }, punchMode: { before: null, after: 'DESK' },
      site: { before: null, after: 'Oficina sur' } },
  }), {
    accion: 'Dio de alta un empleado',
    detalles: ['Empleado: A1 · Ana', 'Sede: Oficina sur', 'Cómo marca: desde su computadora'],
  });
  assert.deepEqual(describirCambio({
    action: 'EMPLOYEE_SITE_CHANGED',
    changes: { employee: { before: null, after: 'A1 · Ana' }, site: { before: 'Matriz', after: 'Oficina sur' } },
  }).detalles, ['Empleado: A1 · Ana', 'Sede: Matriz → Oficina sur']);
  assert.deepEqual(describirCambio({ action: 'EMPLOYEE_PIN_RESET', changes: { employee: { before: null, after: 'A1 · Ana' } } }),
    { accion: 'Restableció el PIN de un empleado', detalles: ['Empleado: A1 · Ana'] });
});

test('historial: en teletrabajo «from» es «Desde»; en el horario, «Rige desde»', () => {
  assert.deepEqual(describirCambio({
    action: 'REMOTE_WORK_REMOVED',
    changes: { employee: { before: null, after: 'A1 · Ana' }, from: { before: '2027-01-05', after: null },
      to: { before: '2027-01-09', after: null } },
  }).detalles, ['Empleado: A1 · Ana', 'Desde: 05/01/2027', 'Hasta: 09/01/2027']);
});

test('historial: la consulta lleva solo los filtros elegidos', () => {
  assert.equal(consultaHistorial(0), 'page=0');
  assert.equal(consultaHistorial(2, { accion: 'EMPLOYEE_PIN_RESET', empleadoId: '7', desde: '2026-12-01', hasta: '' }),
    'page=2&action=EMPLOYEE_PIN_RESET&employeeId=7&from=2026-12-01');
});

test('historial: rango de fechas en orden y de hasta 3 meses (como el servidor)', () => {
  assert.equal(problemaDeFiltroHistorial({}), null);
  assert.equal(problemaDeFiltroHistorial({ desde: '2026-12-01' }), null);
  assert.equal(problemaDeFiltroHistorial({ desde: '2026-10-01', hasta: '2027-01-01' }), null);
  assert.match(problemaDeFiltroHistorial({ desde: '2026-10-01', hasta: '2027-01-02' }), /3 meses/);
  assert.match(problemaDeFiltroHistorial({ desde: '2026-12-10', hasta: '2026-12-01' }), /posterior/);
});

test('historial: filtrar vuelve a la primera página con el filtro; un rango malo no consulta', async () => {
  const pedidos = [];
  const p = new PanelPresenter(vista, modelo({ historial: async (pagina, filtro) => { pedidos.push([pagina, filtro]); return []; } }),
    reloj);
  await p.iniciar();
  await p.filtrarHistorial({ accion: '', empleadoId: '', desde: '2026-12-10', hasta: '2026-12-01' });
  assert.equal(pedidos.length, 0);
  assert.match(vista.ultima('mostrarErrorHistorial').args[0], /posterior/);

  const filtro = { accion: 'SITE_CREATED', empleadoId: '', desde: '', hasta: '' };
  await p.filtrarHistorial(filtro);
  assert.deepEqual(pedidos, [[0, filtro]]);
  await p.cargarHistorial({ masAntiguos: true });
  assert.deepEqual(pedidos[1], [1, filtro]);   // «Ver más» sigue con el mismo filtro
});

test('historial: los filtros traen todas las acciones y, si su rol puede, los empleados', async () => {
  const p = new PanelPresenter(vista, modelo({ empleados: async () => [{ id: 7, code: 'A1', name: 'Ana' }] }), reloj);
  await p.iniciar();
  await p.prepararFiltrosHistorial();
  const { acciones, empleados } = vista.ultima('llenarFiltrosHistorial').args[0];
  assert.ok(acciones.some(([codigo]) => codigo === 'EMPLOYEE_PIN_RESET'));
  assert.deepEqual(empleados, [{ id: 7, code: 'A1', name: 'Ana' }]);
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

// ---------- Facilidad de uso: filtros, días, ficha y ubicar-y-activar ----------
test('buscar: sin tildes ni mayúsculas, en cualquiera de los campos', () => {
  assert.ok(coincide('perez', 'Ana Pérez'));
  assert.ok(coincide('', 'cualquiera'));
  assert.ok(coincide('07', 'Ana', '007'));
  assert.equal(coincide('beto', 'Ana Pérez'), false);
});

test('filtrar el día: por indicador y por nombre, con los mismos criterios del resumen', () => {
  const filas = resumir([registro(1, 'Ana', 'ENTRADA', '12:58'), registro(2, 'Beto', 'ENTRADA', '13:20'),
    registro(3, 'Caro', 'SALIDA', '22:00')], atrasosDelDia({ 1: 0, 2: 20 }));
  assert.deepEqual(filtrarFilas(filas, { estado: 'ATRASO' }).map((f) => f.nombre), ['Beto']);
  assert.deepEqual(filtrarFilas(filas, { estado: 'A_TIEMPO' }).map((f) => f.nombre), ['Ana']);
  assert.deepEqual(filtrarFilas(filas, { estado: 'SALIERON' }).map((f) => f.nombre), ['Caro']);
  assert.deepEqual(filtrarFilas(filas, { texto: 'car' }).map((f) => f.nombre), ['Caro']);
  assert.equal(filtrarFilas(filas, {}).length, 3);
});

test('filtrar empleados por nombre, código o cargo', () => {
  const lista = [{ name: 'Ana Pérez', code: '01', position: 'Contadora' }, { name: 'Beto', code: '02', position: null }];
  assert.deepEqual(filtrarEmpleados(lista, 'conta').map((e) => e.name), ['Ana Pérez']);
  assert.deepEqual(filtrarEmpleados(lista, '02').map((e) => e.name), ['Beto']);
  assert.equal(filtrarEmpleados(lista, '').length, 2);
});

test('sumar días cruza meses y años', () => {
  assert.equal(sumarDias('2026-12-31', 1), '2027-01-01');
  assert.equal(sumarDias('2026-03-01', -1), '2026-02-28');
});

test('duración del intervalo en palabras', () => {
  assert.equal(duracion(60), '1 min');
  assert.equal(duracion(30), '30 s');
});

test('el mismo indicador otra vez quita el filtro; el texto se conserva', async () => {
  const p = new PanelPresenter(vista, modelo(), reloj);
  p.filtrarAsistencia({ estado: 'ATRASO' });
  p.filtrarAsistencia({ texto: 'ana' });
  assert.deepEqual(p.filtro, { texto: 'ana', estado: 'ATRASO' });
  p.filtrarAsistencia({ estado: 'ATRASO' });
  assert.deepEqual(p.filtro, { texto: 'ana', estado: null });
});

test('día anterior: mueve la fecha y vuelve a cargar', async () => {
  vista = vistaFalsa({ fecha: '2026-12-16' });
  const p = new PanelPresenter(vista, modelo(), reloj);
  await p.cambiarDia(-1);
  assert.deepEqual(vista.ultima('ponerFecha').args, ['2026-12-15']);
  assert.ok(vista.ultima('mostrarNavegacionFecha'));
});

test('ficha: guarda solo lo que cambió; cambiar la forma de marcar se confirma', async () => {
  const llamadas = [];
  const m = modelo({ cambiarModo: async (id, modo) => { llamadas.push(['modo', id, modo]); },
    cambiarSede: async (id, sede) => { llamadas.push(['sede', id, sede]); } });
  await new PanelPresenter(vista, m, reloj).accionEmpleado('guardar-ficha',
    { id: 7, name: 'Ana', siteId: 2, punchMode: 'DESK', cambios: { sede: true, modo: true } });
  assert.deepEqual(llamadas, []);   // no confirmó: nada

  vista = vistaFalsa({ confirmar: true });
  await new PanelPresenter(vista, m, reloj).accionEmpleado('guardar-ficha',
    { id: 7, name: 'Ana', siteId: 2, punchMode: 'DESK', cambios: { sede: true, modo: true } });
  assert.deepEqual(llamadas, [['modo', 7, 'DESK'], ['sede', 7, 2]]);
  assert.match(vista.ultima('mostrarExito').args[0], /Ana/);

  llamadas.length = 0;
  vista = vistaFalsa();
  await new PanelPresenter(vista, m, reloj).accionEmpleado('guardar-ficha',
    { id: 7, name: 'Ana', siteId: 3, punchMode: 'TABLET', cambios: { sede: true, modo: false } });
  assert.deepEqual(llamadas, [['sede', 7, 3]]);   // solo la sede: sin confirmar
  assert.equal(vista.ultima('confirmar'), undefined);
});

test('ubicar la sede principal desde «Desde su computadora» activa ese modo al guardar', async () => {
  let sedes = [{ ...PRINCIPAL, latitude: null, longitude: null, radiusM: null }];
  const activaciones = [];
  const m = modelo({ sedes: async () => sedes,
    guardarSede: async (d) => { sedes = [{ ...PRINCIPAL, latitude: d.latitud, longitude: d.longitud, radiusM: d.radio }]; },
    activarEscritorio: async (d) => { activaciones.push(d); return { punchMode: 'DESK', latitude: d.latitud, longitude: d.longitud, radiusM: d.radio }; } });
  const p = new PanelPresenter(vista, m, reloj);
  await p.cargarConfiguracion();
  await p.guardarSede({ id: PRINCIPAL.id, nombre: PRINCIPAL.name, conUbicacion: true, latitud: -2.1, longitud: -79.9,
    radio: 150, luegoEscritorio: true });
  assert.deepEqual(activaciones, [{ latitud: -2.1, longitud: -79.9, radio: 150 }]);
  assert.match(vista.ultima('mostrarExitoConfiguracion').args[0], /desde su computadora/);
});

// ---------- Sin marcar y resumen por período ----------
test('sin marcar: el backend dice quién; pendiente o ausente es una fila propia, se cuenta y se filtra', () => {
  const atrasos = { ...atrasosDelDia({ 1: 0 }), missing: [
    { employeeId: 9, code: '09', name: 'Zoila Vera', absent: false },
    { employeeId: 8, code: '08', name: 'Beto Ruiz', absent: true }] };
  const filas = resumir([registro(1, 'Ana', 'ENTRADA', '12:58')], atrasos);
  const zoila = filas.find((f) => f.empleadoId === 9);
  assert.equal(zoila.estado, 'SIN_MARCAR');
  assert.equal(zoila.iniciales, 'ZV');
  assert.equal(filas.find((f) => f.empleadoId === 8).estado, 'AUSENTE');
  assert.equal(indicadores(filas).sinMarcar, 2);
  assert.equal(indicadores(filas).presentes, 1);
  assert.deepEqual(filtrarFilas(filas, { estado: 'SIN_MARCAR' }).map((f) => f.nombre), ['Zoila Vera', 'Beto Ruiz']);
  const lineas = csv(filas).split('\r\n');
  assert.ok(lineas[2].endsWith('"No ha marcado"'));
  assert.ok(lineas[3].endsWith('"Ausente"'));
  assert.equal(iniciales('  ana   maría pérez '), 'AM');
});

test('feriado y permisos: el subtítulo lo dice, nadie tiene atraso y el justificado sin marcas tiene su fila', () => {
  const atrasos = { ...atrasosDelDia({ 1: null }), holiday: 'Carnaval',
    justified: [{ employeeId: 5, code: '05', name: 'Caro Paz', leaveType: 'VACACIONES' }] };
  assert.match(subtitulo(atrasos), /Feriado: Carnaval/);
  const filas = resumir([registro(1, 'Ana', 'ENTRADA', '13:30')], atrasos);
  assert.equal(filas.find((f) => f.empleadoId === 1).estado, 'FERIADO');
  const caro = filas.find((f) => f.empleadoId === 5);
  assert.equal(caro.estado, 'JUSTIFICADO');
  assert.equal(caro.permiso, 'VACACIONES');
  assert.equal(indicadores(filas).sinMarcar, 0);   // un permiso no es «sin marcar»
});

test('períodos de un toque: este mes, el mes pasado (también en enero) y los últimos 7 días', () => {
  assert.deepEqual(periodoPredefinido('ESTE_MES', '2026-12-16'), { desde: '2026-12-01', hasta: '2026-12-16' });
  assert.deepEqual(periodoPredefinido('MES_PASADO', '2026-12-16'), { desde: '2026-11-01', hasta: '2026-11-30' });
  assert.deepEqual(periodoPredefinido('MES_PASADO', '2027-01-10'), { desde: '2026-12-01', hasta: '2026-12-31' });
  assert.deepEqual(periodoPredefinido('ULTIMOS_7', '2026-12-16'), { desde: '2026-12-10', hasta: '2026-12-16' });
});

test('período: fechas obligatorias, en orden y de hasta 62 días', () => {
  assert.match(problemaDePeriodo({ desde: '', hasta: '2026-12-01' }), /Elige/);
  assert.match(problemaDePeriodo({ desde: '2026-12-02', hasta: '2026-12-01' }), /posterior/);
  assert.equal(problemaDePeriodo({ desde: '2026-11-01', hasta: '2027-01-01' }), null);   // 62 días
  assert.match(problemaDePeriodo({ desde: '2026-11-01', hasta: '2027-01-02' }), /62/);
});

test('resumen del período: horas como reloj en pantalla y decimales con coma en el CSV', () => {
  assert.equal(horasYMinutos(545), '9:05');
  assert.equal(horasYMinutos(10_000), '166:40');
  const [cabecera, fila, confianza] = csvPeriodo([
    { code: '01', name: 'Ana', siteId: 1, controlled: true, active: true, leftOn: null, workingDays: 20,
      attendedDays: 17, justifiedDays: 2, absentDays: 1, pendingDays: 0, restDaysWorked: 1, lateCount: 2,
      lateMinutes: 16, incompleteWorkdays: 1, workedMinutes: 9605 },
    { code: '02', name: 'Beto', siteId: 2, controlled: false, active: false, leftOn: '2026-12-10', workingDays: null,
      attendedDays: null, justifiedDays: null, absentDays: null, pendingDays: null, restDaysWorked: 0, lateCount: 0,
      lateMinutes: 0, incompleteWorkdays: 0, workedMinutes: 90 },
  ], [{ id: 1, name: 'Matriz' }]).split('\r\n');
  assert.ok(cabecera.startsWith('"Código";"Empleado";"Sede";"Estado"'));
  assert.equal(fila, '"01";"Ana";"Matriz";"Activo";"Sí";"20";"17";"2";"1";"0";"2";"16";"1";"1";"160,08"');
  assert.equal(confianza, '"02";"Beto";"";"De baja desde el 10/12/2026";"No (confianza)";"";"";"";"";"";"0";"0";"0";"0";"1,50"');
});

test('cambiar a la vista por período: empieza con este mes y pide el resumen', async () => {
  const pedidos = [];
  const m = modelo({ resumenPeriodo: async (d, h) => { pedidos.push([d, h]); return { from: d, to: h, configured: true, employees: [] }; } });
  const p = new PanelPresenter(vista, m, reloj);
  await p.cambiarVistaAsistencia('PERIODO');
  assert.equal(pedidos.length, 1);
  assert.match(pedidos[0][0], /-01$/);
  assert.ok(vista.ultima('pintarPeriodo'));

  await p.elegirPeriodo({ desde: '2026-12-10', hasta: '2026-12-01' });   // al revés: no pide
  assert.equal(pedidos.length, 1);
  assert.match(vista.ultima('mostrarErrorPeriodo').args[0], /posterior/);
});

// ---------- Aviso de privacidad ----------
test('aviso: mismos límites que el servidor', () => {
  const bien = { texto: 'Aviso', contacto: '', dias: 90 };
  assert.equal(problemaDeAviso(bien), null);
  assert.match(problemaDeAviso({ ...bien, texto: '   ' }), /texto/);
  assert.match(problemaDeAviso({ ...bien, texto: 'x'.repeat(8001) }), /8000/);
  assert.match(problemaDeAviso({ ...bien, contacto: 'x'.repeat(201) }), /200/);
  assert.match(problemaDeAviso({ ...bien, dias: 29 }), /30 a 365/);
  assert.match(problemaDeAviso({ ...bien, dias: 366 }), /30 a 365/);
  assert.match(problemaDeAviso({ ...bien, dias: Number.NaN }), /30 a 365/);
});

test('aviso: la ficha dice qué versión aceptó y si puede marcar', () => {
  const fecha = (v) => `[${v}]`;
  assert.equal(nombreVersionAviso('base-1'), 'la plantilla base (v1)');
  assert.equal(nombreVersionAviso('empresa-3'), 'la versión 3');
  assert.equal(textoAcuseAviso({ acceptedVersion: 'empresa-3', acceptedAt: 'x', upToDate: true }, fecha),
    'Aceptó la versión 3 el [x].');
  assert.match(textoAcuseAviso({ acceptedVersion: null, acceptedAt: null, upToDate: false }, fecha),
    /^Todavía no acepta el aviso\. No puede marcar/);
  assert.match(textoAcuseAviso({ acceptedVersion: 'base-1', acceptedAt: 'x', upToDate: false }, fecha),
    /plantilla base \(v1\) el \[x\], pero ya hay una nueva/);
});

test('historial: la publicación del aviso dice la versión de antes y la de ahora', () => {
  assert.deepEqual(describirCambio({ action: 'PRIVACY_NOTICE_PUBLISHED', changes: {
    version: { before: 'base-1', after: 'empresa-1' },
    retentionDays: { before: 90, after: 60 },
  } }), { accion: 'Publicó el aviso de privacidad', detalles: [
    'Aviso: la plantilla base (v1) → la versión 1',
    'Días que se guardan fotos y ubicación: 90 días → 60 días',
  ] });
});

test('publicar el aviso: pide confirmar y envía la versión que se leyó', async () => {
  const pedidos = [];
  const v = vistaFalsa({ confirmar: Promise.resolve(true) });
  const p = new PanelPresenter(v, modelo({
    publicarAviso: async (b) => { pedidos.push(b); return { ...AVISO_BASE, version: 'empresa-1', number: 1, byDefault: false }; },
  }), reloj);
  await p.iniciar();
  await p.cargarAviso();
  await p.publicarAviso({ texto: 'Nuevo', contacto: 'rrhh@demo.ec', dias: 60 });
  assert.match(v.ultima('confirmar').args[0], /volver|deberán leerla/);
  assert.deepEqual(pedidos, [{ texto: 'Nuevo', contacto: 'rrhh@demo.ec', dias: 60, version: 'base-1' }]);
  assert.equal(v.ultima('mostrarAviso').args[0].version, 'empresa-1');
  assert.match(v.ultima('mostrarExito').args[0], /versión 1/);
});

test('publicar el aviso: un borrador mal no llega al servidor', async () => {
  let pedidos = 0;
  const v = vistaFalsa({ confirmar: Promise.resolve(true) });
  const p = new PanelPresenter(v, modelo({ publicarAviso: async () => { pedidos++; } }), reloj);
  await p.iniciar();
  await p.publicarAviso({ texto: '', contacto: '', dias: 90 });
  assert.equal(pedidos, 0);
  assert.match(v.ultima('mostrarErrorAviso').args[0], /texto/);
});

test('publicar el aviso: si otra administradora publicó antes, muestra la suya', async () => {
  let leidas = 0;
  const v = vistaFalsa({ confirmar: Promise.resolve(true) });
  const p = new PanelPresenter(v, modelo({
    aviso: async () => { leidas++; return leidas > 1 ? { ...AVISO_BASE, version: 'empresa-2' } : AVISO_BASE; },
    publicarAviso: async () => { throw errorApi(409, 'AVISO_CAMBIO', 'El aviso cambió.'); },
  }), reloj);
  await p.iniciar();
  await p.cargarAviso();
  await p.publicarAviso({ texto: 'Nuevo', contacto: '', dias: 90 });
  assert.equal(v.ultima('mostrarErrorAviso').args[0], 'El aviso cambió.');
  assert.equal(v.ultima('mostrarAviso').args[0].version, 'empresa-2');
});

test('ficha: el estado del aviso no se pinta en la ficha de otro empleado', async () => {
  // La vista falsa no guarda propiedades: aquí basta un objeto con la ficha abierta (la del empleado 8)
  const vista = { empleadoFicha: { id: 8 }, mostrarAcuseAviso: (t) => { vista.texto = t; } };
  const p = new PanelPresenter(vista, modelo(), reloj);
  await p.mostrarAcuseAviso(7);
  assert.equal(vista.texto, undefined);
  await p.mostrarAcuseAviso(8);
  assert.match(vista.texto, /Todavía no acepta/);
});

// ---------- Fotos y ubicación borradas por plazo ----------
test('lugar: una marca con la ubicación borrada por plazo no pasa a «fuera de zona» ni a «sin ubicación»', () => {
  const vacia = { latitud: null, longitud: null, precisionM: null, distanciaM: null };
  const enLaOficina = lugar({ origen: 'DESK', sede: 'Matriz', datosBorrados: true,
    ubicacion: { ...vacia, fueraDeZona: false } });
  assert.equal(enLaOficina.fueraDeZona, false);   // sin el sello, esto salía «fuera de zona»
  assert.equal(enLaOficina.borrada, true);
  assert.equal(enLaOficina.mapa, null);
  assert.equal(enLaOficina.sede, 'Matriz');
  // Lo que se decidió al marcar se respeta: si fue fuera de zona, lo sigue siendo
  assert.equal(lugar({ origen: 'REMOTE', datosBorrados: true, ubicacion: { ...vacia, fueraDeZona: true } }).fueraDeZona,
    true);
  // La de la tablet solo pierde la foto
  assert.equal(lugar({ origen: 'TABLET', ubicacion: null, datosBorrados: true }).borrada, true);
  // Sin sello, sigue como siempre: sin coordenadas es «sin ubicación» y fuera de zona
  assert.equal(lugar({ origen: 'DESK', ubicacion: { ...vacia, fueraDeZona: true } }).fueraDeZona, true);
});

test('marcaciones: la foto borrada por plazo se dice así en la tabla y en el CSV', () => {
  const borrada = marcaCruda({ withPhoto: false, dataPurged: true });
  assert.equal(filaDeMarca(borrada).borrada, true);
  const [, fila] = csvMarcas([borrada]).split('\r\n');
  assert.match(fila, /"Borrada por plazo"/);
  const [, sinFoto] = csvMarcas([marcaCruda({ withPhoto: false })]).split('\r\n');
  assert.doesNotMatch(sinFoto, /Borrada/);
});

test('publicar el aviso con menos días avisa que lo más antiguo se borra esta madrugada', () => {
  assert.doesNotMatch(confirmacionAviso(90, 90), /madrugada/);
  assert.doesNotMatch(confirmacionAviso(120, 90), /madrugada/);
  assert.match(confirmacionAviso(30, 90), /de 90 a 30 días: las fotos y ubicaciones de más de 30 días se borrarán esta madrugada/);
});

// ---------- Novedades: orden por columna ----------
test('novedades: ordenar por columna; los «—» al final y a igual valor por nombre', async () => {
  const { ordenarNovedades, siguienteOrden } = await import('../../main/resources/META-INF/resources/js/panel/reporte.js');
  const filas = [
    { name: 'Beto', controlled: true, absentDays: 2, lateMinutes: 10 },
    { name: 'Ana', controlled: true, absentDays: 2, lateMinutes: 30 },
    { name: 'Caro', controlled: false, absentDays: null, lateMinutes: 0 },
    { name: 'Dani', controlled: true, absentDays: 0, lateMinutes: 5 },
  ];
  assert.deepEqual(ordenarNovedades(filas, { columna: 'absentDays', ascendente: false }).map((f) => f.name),
    ['Ana', 'Beto', 'Dani', 'Caro']);
  assert.deepEqual(ordenarNovedades(filas, { columna: 'absentDays', ascendente: true }).map((f) => f.name),
    ['Dani', 'Ana', 'Beto', 'Caro']);
  assert.deepEqual(ordenarNovedades(filas, { columna: 'lateMinutes', ascendente: false }).map((f) => f.name),
    ['Ana', 'Beto', 'Dani', 'Caro']);   // Caro no tiene control de horario: sus minutos no cuentan
  assert.deepEqual(ordenarNovedades(filas, { columna: 'name', ascendente: false }).map((f) => f.name),
    ['Dani', 'Caro', 'Beto', 'Ana']);
  assert.equal(filas[0].name, 'Beto');   // no cambia la lista original
  assert.deepEqual(siguienteOrden({ columna: 'absentDays', ascendente: false }, 'absentDays'),
    { columna: 'absentDays', ascendente: true });
  assert.deepEqual(siguienteOrden({ columna: 'name', ascendente: true }, 'absentDays'),
    { columna: 'absentDays', ascendente: false });
  assert.deepEqual(siguienteOrden(null, 'name'), { columna: 'name', ascendente: true });
});
