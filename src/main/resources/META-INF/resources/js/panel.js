import { api } from './shared/api.js';
import { hora, hoyIso, minutosDelDia } from './shared/tiempo.js';

// TODO: horario desde el backend
const HORA_ENTRADA = 8 * 60;   // 08:00, en minutos
const TOLERANCIA_MIN = 5;
const REFRESCAR_HOY_MS = 30_000;

const VISTAS = ['cargando', 'ingreso', 'panel'];

const $ = (id) => document.getElementById(id);
let resumenActual = [];
let refresco = null;

function mostrar(vista) {
  for (const v of VISTAS) {
    $(`vista-${v}`).hidden = v !== vista;
  }
}

// ---------- Sesión: la empresa sale de la sesión del servidor, nunca del enlace ----------
async function iniciar() {
  try {
    entrar(await api('api/admin/me', { metodo: 'GET' }));
  } catch (error) {
    prepararIngreso(error.estado === 401 ? null : error.mensaje);
  }
}

function prepararIngreso(mensaje = null) {
  clearInterval(refresco);
  resumenActual = [];
  olvidarFotos();
  $('filas').replaceChildren();
  $('error-ingreso').textContent = mensaje ?? '';
  $('error-ingreso').hidden = !mensaje;
  mostrar('ingreso');
  $('correo').focus();
}

async function ingresar(evento) {
  evento.preventDefault();
  try {
    const perfil = await api('api/admin/login', {
      cuerpo: { email: $('correo').value, password: $('contrasena').value },
    });
    $('contrasena').value = '';
    entrar(perfil);
  } catch (error) {
    $('error-ingreso').textContent = error.mensaje;
    $('error-ingreso').hidden = false;
  }
}

function entrar({ name, company }) {
  $('empresa').textContent = company.name;
  mostrarSeccion('asistencia');
  $('marca').textContent = company.name.charAt(0).toUpperCase();
  $('administradora').textContent = name;
  $('fecha').value = hoyIso();
  mostrar('panel');
  cargar();
  clearInterval(refresco);
  refresco = setInterval(() => {
    if ($('fecha').value === hoyIso()) {
      cargar();   // solo el día actual cambia
    }
  }, REFRESCAR_HOY_MS);
}

// ---------- Pestañas ----------
function mostrarSeccion(seccion) {
  for (const pestana of document.querySelectorAll('.pestana')) {
    const activa = pestana.dataset.seccion === seccion;
    pestana.setAttribute('aria-selected', String(activa));
    $(`seccion-${pestana.dataset.seccion}`).hidden = !activa;
  }
  if (seccion === 'empleados') {
    cargarEmpleados();
  }
}

// ---------- Empleados (módulo base) ----------
async function cargarEmpleados() {
  try {
    const empleados = await api('api/admin/employees', { metodo: 'GET' });
    $('filas-empleados').replaceChildren(...empleados.map(filaEmpleado));
    $('vacio-empleados').hidden = empleados.length > 0;
    $('error-empleados').hidden = true;
  } catch (error) {
    errorEmpleados(error);
  }
}

function filaEmpleado({ id, code, name, position, active, pinPending }) {
  const tr = document.createElement('tr');
  const estado = celda();
  estado.firstChild.append(crear('span', active ? 'chip chip--exito' : 'chip chip--neutro', active ? 'Activo' : 'De baja'));
  if (active && pinPending) {
    estado.firstChild.append(' ', crear('span', 'chip chip--ambar', 'PIN por definir'));
  }
  const acciones = celda();
  if (active) {
    acciones.firstChild.append(
      accion('Restablecer PIN', () => restablecerPin(id, name)),
      ' ',
      accion('Dar de baja', () => darDeBaja(id, name)));
  } else {
    acciones.firstChild.append(accion('Reactivar', () => reactivar(id)));
  }
  tr.append(texto(code), texto(name), texto(position ?? '—'), estado, acciones);
  return tr;
}

function accion(etiqueta, alPulsar) {
  const boton = crear('button', 'boton boton--secundario', etiqueta);
  boton.type = 'button';
  boton.addEventListener('click', alPulsar);
  return boton;
}

async function darDeAlta(evento) {
  evento.preventDefault();
  try {
    const creado = await api('api/admin/employees', {
      cuerpo: { code: $('nuevo-codigo').value, name: $('nuevo-nombre').value, position: $('nuevo-cargo').value },
    });
    evento.target.reset();
    mostrarPin(`PIN temporal de ${creado.name} (${creado.code})`, creado.temporaryPin);
    cargarEmpleados();
  } catch (error) {
    errorEmpleados(error);
  }
}

async function restablecerPin(id, nombre) {
  if (!confirm(`¿Restablecer el PIN de ${nombre}? Su sesión en el celular se cerrará.`)) return;
  try {
    const { temporaryPin } = await api(`api/admin/employees/${id}/reset-pin`);
    mostrarPin(`Nuevo PIN temporal de ${nombre}`, temporaryPin);
    cargarEmpleados();
  } catch (error) {
    errorEmpleados(error);
  }
}

async function darDeBaja(id, nombre) {
  if (!confirm(`¿Dar de baja a ${nombre}? No podrá ingresar ni marcar; su historial se conserva.`)) return;
  await accionSimple(`api/admin/employees/${id}/deactivate`);
}

async function reactivar(id) {
  await accionSimple(`api/admin/employees/${id}/reactivate`);
}

async function accionSimple(ruta) {
  try {
    await api(ruta);
    cargarEmpleados();
  } catch (error) {
    errorEmpleados(error);
  }
}

function mostrarPin(titulo, pin) {
  $('titulo-pin').textContent = titulo;
  $('pin-temporal').textContent = pin;
  $('aviso-pin').hidden = false;
  $('error-empleados').hidden = true;
}

function errorEmpleados(error) {
  if (error.estado === 401) {
    prepararIngreso(error.mensaje);
    return;
  }
  $('error-empleados').textContent = error.mensaje;
  $('error-empleados').hidden = false;
}

async function salir() {
  await api('api/admin/logout').catch(() => {});
  ocultarPin();
  prepararIngreso();
}

function ocultarPin() {
  $('pin-temporal').textContent = '';   // que no quede en pantalla
  $('aviso-pin').hidden = true;
}

async function cargar() {
  try {
    const registros = await api(`api/admin/daily-report?date=${$('fecha').value}`, { metodo: 'GET' });
    resumenActual = resumir(registros);
    pintar(resumenActual);
    $('error').hidden = true;
  } catch (error) {
    if (error.estado === 401) {
      prepararIngreso(error.mensaje);   // sesión vencida o revocada
      return;
    }
    $('error').textContent = error.mensaje;
    $('error').hidden = false;
  }
}

/** Una fila por empleado (por id: los nombres pueden repetirse), con primera entrada y última salida. */
function resumir(registros) {
  const porPersona = new Map();
  for (const r of registros) {   // ya vienen ordenadas por hora
    const fila = porPersona.get(r.empleadoId)
      ?? { empleadoId: r.empleadoId, nombre: r.nombre, iniciales: r.iniciales, entrada: null, salida: null,
        fotoEntrada: null, fotoSalida: null };
    if (r.tipo === 'ENTRADA' && !fila.entrada) {
      fila.entrada = r.fechaHora;
      fila.fotoEntrada = r.conFoto ? r.marcacionId : null;
    }
    if (r.tipo === 'SALIDA') {
      fila.salida = r.fechaHora;
      fila.fotoSalida = r.conFoto ? r.marcacionId : null;
    }
    porPersona.set(r.empleadoId, fila);
  }
  return [...porPersona.values()].map((fila) => ({ ...fila, atraso: minutosDeAtraso(fila.entrada) }));
}

// ---------- Fotos: se piden una por una y solo las visibles (loading="lazy") ----------
// Las ya descargadas se reutilizan en cada refresco; viven en memoria y se borran al salir.
const miniaturas = new Map();

function foto(marcacionId) {
  return `api/admin/punches/${marcacionId}/photo`;
}

function miniatura(marcacionId, nombre, alPulsar) {
  let boton = miniaturas.get(marcacionId);
  if (!boton) {
    boton = crear('button', 'miniatura');
    boton.type = 'button';
    boton.title = 'Ver fotos';
    const img = crear('img');
    img.src = foto(marcacionId);
    img.loading = 'lazy';
    img.alt = `Foto de ${nombre}`;
    boton.append(img);
    miniaturas.set(marcacionId, boton);
  }
  boton.onclick = alPulsar;
  return boton;
}

function verFotos(nombre, fotoEntrada, fotoSalida) {
  $('titulo-fotos').textContent = nombre;
  const marco = (etiqueta, id) => {
    const figura = crear('figure', 'foto-marcacion');
    if (id) {
      const img = crear('img');
      img.src = foto(id);
      img.alt = `${etiqueta} de ${nombre}`;
      figura.append(img);
    } else {
      figura.append(crear('div', 'foto-marcacion__vacia', 'Sin foto'));
    }
    figura.append(crear('figcaption', null, etiqueta));
    return figura;
  };
  $('fotos').replaceChildren(marco('Entrada', fotoEntrada), marco('Salida', fotoSalida));
  $('dialogo-fotos').showModal();
}

function olvidarFotos() {
  miniaturas.clear();
  $('fotos').replaceChildren();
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

function fila({ nombre, iniciales, entrada, salida, atraso, fotoEntrada, fotoSalida }) {
  const tr = document.createElement('tr');
  const persona = celda();
  persona.firstChild.className = 'persona';
  const retrato = fotoEntrada ?? fotoSalida;
  persona.firstChild.append(
    retrato ? miniatura(retrato, nombre, () => verFotos(nombre, fotoEntrada, fotoSalida)) : crear('span', 'avatar', iniciales),
    crear('span', null, nombre));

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

$('subtitulo').textContent = `Horario de entrada 08:00 · tolerancia ${TOLERANCIA_MIN} min`;
$('fecha').addEventListener('change', cargar);
$('exportar').addEventListener('click', exportar);
$('form-ingreso').addEventListener('submit', ingresar);
$('salir').addEventListener('click', salir);
$('form-empleado').addEventListener('submit', darDeAlta);
$('cerrar-pin').addEventListener('click', ocultarPin);
$('cerrar-fotos').addEventListener('click', () => $('dialogo-fotos').close());
for (const pestana of document.querySelectorAll('.pestana')) {
  pestana.addEventListener('click', () => mostrarSeccion(pestana.dataset.seccion));
}
iniciar();
