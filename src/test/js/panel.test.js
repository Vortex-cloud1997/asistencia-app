import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';
import { PanelPresenter } from '../../main/resources/META-INF/resources/js/panel/presenter.js';
import {
  csv, indicadores, minutosDeAtraso, ordenarPorAtraso, resumir,
} from '../../main/resources/META-INF/resources/js/panel/reporte.js';
import { errorApi, vistaFalsa } from './apoyo.js';

// Guayaquil = UTC-5: 13:00Z son las 08:00 locales
const registro = (empleadoId, nombre, tipo, hhmmUtc, marcacionId = null) => ({
  empleadoId, nombre, iniciales: nombre[0], tipo, fechaHora: `2026-12-11T${hhmmUtc}:00Z`,
  marcacionId, conFoto: marcacionId !== null,
});

// ---------- Reglas del reporte ----------
test('atraso: dentro de la tolerancia es 0; después cuenta los minutos', () => {
  assert.equal(minutosDeAtraso(null), null);
  assert.equal(minutosDeAtraso('2026-12-11T13:05:00Z'), 0);
  assert.equal(minutosDeAtraso('2026-12-11T13:06:00Z'), 6);
});

test('resumir: primera entrada, última salida y fotos de cada una', () => {
  const filas = resumir([
    registro(1, 'Ana', 'ENTRADA', '12:58', 10),
    registro(1, 'Ana', 'SALIDA', '17:00'),
    registro(1, 'Ana', 'ENTRADA', '18:00'),
    registro(1, 'Ana', 'SALIDA', '22:00', 13),
    registro(2, 'Beto', 'ENTRADA', '13:20'),
  ]);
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
    registro(3, 'Caro', 'SALIDA', '22:00')]);
  assert.deepEqual(ordenarPorAtraso(filas).map((f) => f.nombre), ['Beto', 'Ana', 'Caro']);
  assert.deepEqual(indicadores(filas), { presentes: 2, aTiempo: 1, atrasos: 1, salieron: 1 });
});

test('csv: separador «;», comillas escapadas y horas locales', () => {
  const contenido = csv(resumir([registro(1, 'Ana "la jefa"', 'ENTRADA', '13:20')]));
  assert.equal(contenido, '"Empleado";"Entrada";"Salida";"Atraso (min)"\r\n"Ana ""la jefa""";"08:20";"";"20"');
});

// ---------- Presentador ----------
let vista;
const reloj = { cada: () => 1, parar: () => {} };
const perfil = { name: 'Contadora', company: { name: 'Demo' } };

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
