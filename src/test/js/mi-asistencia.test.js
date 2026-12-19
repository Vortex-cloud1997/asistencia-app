import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  diasDelMes, estadoDelDia, lineaDeHoy, marcaEnPalabras, mesesDisponibles, nombreDelMes, totalesDelMes,
} from '../../main/resources/META-INF/resources/js/empleado/asistencia.js';
import { EmpleadoPresenter } from '../../main/resources/META-INF/resources/js/empleado/presenter.js';
import { errorApi, vistaFalsa } from './apoyo.js';

// Las horas van en UTC: 13:03Z es 08:03 en Ecuador
const marca = (cambios = {}) => ({ type: 'ENTRADA', at: '2026-12-17T13:03:00Z', origin: 'DESK', site: 'Matriz',
  otherSite: false, remoteWork: false, withPhoto: true, annulled: false, reason: null, ...cambios });
const dia = (cambios = {}) => ({ date: '2026-12-17', status: 'ASISTIO', minutesLate: 0, holiday: null,
  leaveType: null, punches: [], ...cambios });

// ---------- Traducción (sin cálculos: todo viene del servidor) ----------
test('hoy: solo las marcas válidas, en orden, y los avisos en palabras', () => {
  const linea = lineaDeHoy({ today: dia({ punches: [marca(), marca({ type: 'SALIDA', at: '2026-12-17T18:01:00Z',
    annulled: true }), marca({ type: 'SALIDA', at: '2026-12-17T18:05:00Z' })] }), notices: ['AYER_SIN_SALIDA'] });
  assert.equal(linea.marcas, 'Entrada 08:03 · Salida 13:05');
  assert.deepEqual(linea.avisos, ['Ayer no marcaste la salida: avisa a RR. HH. para que la corrija.']);
  assert.deepEqual(lineaDeHoy({ today: dia(), notices: ['FALTA_ENTRADA'] }),
    { marcas: null, avisos: ['Aún no marcas tu entrada.'] });
});

test('meses: el actual y los 2 anteriores, también al cruzar el año', () => {
  assert.deepEqual(mesesDisponibles('2026-12-18'), ['2026-12', '2026-11', '2026-10']);
  assert.deepEqual(mesesDisponibles('2027-01-05'), ['2027-01', '2026-12', '2026-11']);
  assert.equal(nombreDelMes('2027-01'), 'Enero 2027');
});

test('estado de cada día: atraso con sus minutos, permiso y feriado con su nombre; lo que no aplica no se ve', () => {
  assert.deepEqual(estadoDelDia(dia({ minutesLate: 12 })), ['ambar', 'Atraso 12 min']);
  assert.deepEqual(estadoDelDia(dia()), ['exito', 'A tiempo']);
  assert.deepEqual(estadoDelDia(dia({ status: 'AUSENTE' })), ['peligro', 'Ausente']);
  assert.deepEqual(estadoDelDia(dia({ status: 'JUSTIFICADO', leaveType: 'VACACIONES' })), ['neutro', 'Vacaciones']);
  assert.deepEqual(estadoDelDia(dia({ status: 'FERIADO', holiday: 'Navidad' })), ['neutro', 'Feriado · Navidad']);
  assert.equal(estadoDelDia(dia({ status: 'FUTURO' })), null);
  assert.equal(estadoDelDia(dia({ status: 'NO_APLICA' })), null);
});

test('una marca: sede y foto sí/no, nunca coordenadas; las de RR. HH. dicen que lo fueron y por qué', () => {
  assert.deepEqual(marcaEnPalabras(marca()),
    { texto: 'Entrada 08:03', detalle: 'Celular · Matriz · con foto', anulada: false, nota: null });
  assert.equal(marcaEnPalabras(marca({ origin: 'MANUAL', site: null, reason: 'OLVIDO' })).nota,
    'Agregada por RR. HH. · Olvidó marcar');
  const anulada = marcaEnPalabras(marca({ annulled: true, reason: 'MARCO_POR_ERROR' }));
  assert.equal(anulada.anulada, true);
  assert.equal(anulada.nota, 'Anulada por RR. HH. · Marcó por error');
});

test('el mes: del más reciente al más antiguo, sin los días que no llegan; los totales tal cual del servidor', () => {
  const mes = { month: '2026-12', controlled: true,
    totals: { workingDays: 3, attendedDays: 2, justifiedDays: 0, absentDays: 1, lateCount: 1, lateMinutes: 12,
      incompleteWorkdays: 0 },
    days: [dia({ date: '2026-12-15', status: 'AUSENTE' }),
      dia({ date: '2026-12-16', minutesLate: 12, punches: [marca({ at: '2026-12-16T13:12:00Z' }),
        marca({ type: 'SALIDA', at: '2026-12-16T22:00:00Z' })] }),
      dia({ date: '2026-12-31', status: 'FUTURO' })] };
  const dias = diasDelMes(mes);
  assert.deepEqual(dias.map((d) => d.titulo), ['Mié 16', 'Mar 15']);
  assert.equal(dias[0].resumen, '08:12 → 17:00');
  assert.deepEqual(totalesDelMes(mes), [['Asistió', 2], ['Atrasos', 1], ['Ausencias', 1], ['Permisos', 0],
    ['Sin salida', 0]]);
  assert.deepEqual(totalesDelMes({ ...mes, controlled: false }), [['Sin salida', 0]]);
});

// ---------- Presentador ----------
const EMPRESA = { code: 'demo', name: 'Demo' };
const PERFIL = { nombre: 'Ana', iniciales: 'A', codigo: '01', empresa: EMPRESA, cambiarPin: false };
const reloj = { despues: () => 1, cancelar: () => {} };
const pwa = { iniciar() {}, revisar() {} };
const modelo = (cambios = {}) => ({
  empresaDelEnlace: null, empresaGuardada: 'demo', cierrePendiente: false, olvidarPerfilAntiguo() {},
  version: async () => ({ version: 'abc' }), perfil: async () => PERFIL, empresa: async () => EMPRESA,
  token: async () => ({ token: 'dcc7b458-199c-4060-a68a-b06afa634b64', estadoRed: 'EN_RED', renovarEnSegundos: 8 }),
  miHoy: async () => ({ today: dia({ punches: [marca()] }), notices: [] }),
  // Sin «mes» responde el actual del servidor (aquí, a propósito, distinto del reloj de la máquina)
  miMes: async (mes) => ({ month: mes ?? '2030-03', controlled: true, totals: { workingDays: 0, attendedDays: 0,
    justifiedDays: 0, absentDays: 0, lateCount: 0, lateMinutes: 0, incompleteWorkdays: 0 }, days: [] }),
  ...cambios,
});

test('al entrar se ve la línea de hoy; si el servidor falla, no se muestra y la credencial sigue', async () => {
  const vista = vistaFalsa({ estaOculta: false });
  await new EmpleadoPresenter(vista, modelo(), pwa, reloj).iniciar();
  await new Promise((r) => setImmediate(r));
  assert.equal(vista.ultima('mostrarHoy').args[0].marcas, 'Entrada 08:03');

  const otra = vistaFalsa({ estaOculta: false });
  await new EmpleadoPresenter(otra, modelo({ miHoy: async () => { throw errorApi(0); } }), pwa, reloj).iniciar();
  await new Promise((r) => setImmediate(r));
  assert.equal(otra.ultima('mostrarHoy').args[0], null);
  assert.equal(otra.ultima('mostrar').args[0], 'qr');
});

test('mis marcaciones: el mes actual lo dice el servidor, navega solo entre los 3 permitidos y al ocultarse se borra', async () => {
  const pedidos = [];
  const vista = vistaFalsa({ estaOculta: false });
  const p = new EmpleadoPresenter(vista, modelo({ miMes: async (mes) => { pedidos.push(mes);
    return modelo().miMes(mes); } }), pwa, reloj);
  await p.iniciar();
  await p.abrirMisMarcaciones();
  assert.equal(vista.ultima('mostrar').args[0], 'mis-marcaciones');
  assert.deepEqual(pedidos, [null]);   // sin mes: no se confía en el reloj del celular
  assert.equal(vista.ultima('mostrarMes').args[0].nombre, 'Marzo 2030');
  assert.equal(vista.ultima('mostrarMes').args[0].siguiente, false);

  await p.cambiarMes(-1);
  await p.cambiarMes(-1);
  await p.cambiarMes(-1);   // ya no hay más atrás: no se pide
  assert.deepEqual(pedidos, [null, '2030-02', '2030-01']);
  assert.equal(vista.ultima('mostrarMes').args[0].anterior, false);
  await p.cambiarMes(1);
  assert.equal(pedidos.at(-1), '2030-02');

  p.cambioDeVisibilidad(true);
  assert.equal(vista.ultima('mostrar').args[0], 'cargando');
  assert.ok(vista.llamadas.some((l) => l.metodo === 'limpiarDatosPersonales'));
});

test('mis marcaciones: sesión vencida → ingreso; sin conexión → aviso en la misma pantalla', async () => {
  const vista = vistaFalsa({ estaOculta: false });
  let falla = errorApi(0);
  const p = new EmpleadoPresenter(vista, modelo({ miMes: async () => { throw falla; } }), pwa, reloj);
  await p.iniciar();
  await p.abrirMisMarcaciones();
  assert.match(vista.ultima('mostrarErrorMes').args[0], /No pudimos conectar/);
  falla = errorApi(401, 'SESION_INVALIDA', 'Sesión vencida');
  await p.cambiarMes(-1);
  assert.equal(vista.ultima('mostrar').args[0], 'login');
});
