import { api } from './api.js';
import { hora, hoyIso, minutosDelDia } from './tiempo.js';

// TODO: horario desde el backend
const HORA_ENTRADA = 8 * 60;   // 08:00, en minutos
const TOLERANCIA_MIN = 5;
const REFRESCAR_HOY_MS = 30_000;

const $ = (id) => document.getElementById(id);
let resumenActual = [];

const empresa = new URLSearchParams(location.search).get('empresa');

async function cargar() {
  const fecha = $('fecha').value;
  try {
    if (!empresa) {
      throw { mensaje: 'Falta la empresa en el enlace (por ejemplo, hoy.html?empresa=demo).' };
    }
    const registros = await api(`api/hoy?empresa=${encodeURIComponent(empresa)}&fecha=${fecha}`, { metodo: 'GET' });
    resumenActual = resumir(registros);
    pintar(resumenActual);
    $('error').hidden = true;
  } catch (error) {
    $('error').textContent = error.mensaje;
    $('error').hidden = false;
  }
}

/** Una fila por empleado (por id: los nombres pueden repetirse), con primera entrada y última salida. */
function resumir(registros) {
  const porPersona = new Map();
  for (const r of registros) {   // ya vienen ordenadas por hora
    const fila = porPersona.get(r.empleadoId)
      ?? { empleadoId: r.empleadoId, nombre: r.nombre, iniciales: r.iniciales, entrada: null, salida: null };
    if (r.tipo === 'ENTRADA' && !fila.entrada) {
      fila.entrada = r.fechaHora;
    }
    if (r.tipo === 'SALIDA') {
      fila.salida = r.fechaHora;
    }
    porPersona.set(r.empleadoId, fila);
  }
  return [...porPersona.values()].map((fila) => ({ ...fila, atraso: minutosDeAtraso(fila.entrada) }));
}

function minutosDeAtraso(entrada) {
  if (!entrada) {
    return null;
  }
  const tarde = minutosDelDia(entrada) - HORA_ENTRADA;
  return tarde > TOLERANCIA_MIN ? tarde : 0;
}

function pintar(filas) {
  // atrasos primero
  const ordenadas = [...filas].sort((a, b) => (b.atraso ?? -1) - (a.atraso ?? -1) || a.nombre.localeCompare(b.nombre));
  $('filas').replaceChildren(...ordenadas.map(fila));
  $('vacio').hidden = filas.length > 0;

  const presentes = filas.filter((f) => f.entrada);
  $('k-presentes').textContent = presentes.length;
  $('k-a-tiempo').textContent = presentes.filter((f) => f.atraso === 0).length;
  $('k-atrasos').textContent = presentes.filter((f) => f.atraso > 0).length;
  $('k-salieron').textContent = filas.filter((f) => f.salida).length;
}

function fila({ nombre, iniciales, entrada, salida, atraso }) {
  const tr = document.createElement('tr');
  const persona = celda();
  persona.firstChild.className = 'persona';
  persona.firstChild.append(crear('span', 'avatar', iniciales), crear('span', null, nombre));

  const estado = celda();
  if (atraso === null) {
    estado.firstChild.append(crear('span', 'chip chip--neutro', 'Solo salida'));
  } else if (atraso > 0) {
    estado.firstChild.append(crear('span', 'chip chip--ambar', `Atraso ${atraso} min`));
  } else {
    estado.firstChild.append(crear('span', 'chip chip--exito', 'A tiempo'));
  }

  tr.append(persona, texto(entrada ? hora(entrada) : '—'), texto(salida ? hora(salida) : '—'), estado);
  return tr;
}

const celda = () => {
  const td = document.createElement('td');
  td.append(document.createElement('div'));
  return td;
};
const texto = (valor) => crear('td', null, valor);

function crear(etiqueta, clase, valor) {
  const elemento = document.createElement(etiqueta);
  if (clase) {
    elemento.className = clase;
  }
  if (valor !== undefined) {
    elemento.textContent = valor;
  }
  return elemento;
}

/** CSV que Excel abre bien: separador ";" y BOM para las tildes. */
function exportar() {
  const lineas = [['Empleado', 'Entrada', 'Salida', 'Atraso (min)']];
  for (const f of resumenActual) {
    lineas.push([f.nombre, f.entrada ? hora(f.entrada) : '', f.salida ? hora(f.salida) : '', f.atraso ?? '']);
  }
  const csv = lineas.map((l) => l.map((v) => `"${String(v).replaceAll('"', '""')}"`).join(';')).join('\r\n');
  const enlace = document.createElement('a');
  enlace.href = URL.createObjectURL(new Blob(['﻿' + csv], { type: 'text/csv;charset=utf-8' }));
  enlace.download = `asistencia-${$('fecha').value}.csv`;
  enlace.click();
  URL.revokeObjectURL(enlace.href);
}

$('fecha').value = hoyIso();
$('subtitulo').textContent = `Horario de entrada 08:00 · tolerancia ${TOLERANCIA_MIN} min`;
$('fecha').addEventListener('change', cargar);
$('exportar').addEventListener('click', exportar);
cargar();
setInterval(() => {
  if ($('fecha').value === hoyIso()) {
    cargar();   // solo el día actual cambia
  }
}, REFRESCAR_HOY_MS);
