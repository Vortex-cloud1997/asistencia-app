import QrScanner from '../vendor/qr-scanner.min.js';
import { api } from './api.js';
import { fechaLarga, hora, horaConSegundos, relojEn } from './tiempo.js';

const LLAVE = 'asistencia.llaveEquipo';
const CAMARA = 'asistencia.camara';
const CADA_LATIDO_MS = 60_000;
const PAUSA_TRAS_MARCAR_MS = 3500;   // tiempo para leer el resultado antes de volver a escanear
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const $ = (id) => document.getElementById(id);
let escaner = null;
let ocupado = false;
let ultimoLeido = { texto: null, en: 0 };
let ultimoLatido = null;

const llave = () => localStorage.getItem(LLAVE);
const cabeceras = () => ({ 'X-Llave-Equipo': llave() });

// ---------- Configuración ----------
function mostrarConfig(mensaje) {
  escaner?.stop();
  $('vista-quiosco').hidden = true;
  $('vista-config').hidden = false;
  $('tipo-camara').value = localStorage.getItem(CAMARA) ?? 'user';
  $('error-config').hidden = !mensaje;
  $('error-config').textContent = mensaje ?? '';
}

async function guardarConfig(evento) {
  evento.preventDefault();
  localStorage.setItem(LLAVE, $('llave').value.trim());
  localStorage.setItem(CAMARA, $('tipo-camara').value);
  try {
    await latir();   // probar la llave antes de empezar
    $('llave').value = '';
    iniciarQuiosco();
  } catch (error) {
    mostrarConfig(error.estado === 401 ? 'La llave no es válida.' : error.mensaje);
  }
}

// ---------- Latido ----------
async function latir() {
  await api('api/latido', { cabeceras: cabeceras() });
  ultimoLatido = Date.now();
  pintarRed(true, 'Red de la empresa: conectada');
}

async function latirSinFallar() {
  try {
    await latir();
  } catch (error) {
    if (error.estado === 401) {
      mostrarConfig('La llave de este equipo ya no es válida.');
      return;
    }
    pintarRed(false, error.mensaje);
  }
}

function pintarRed(ok, texto) {
  $('punto-red').className = `punto ${ok ? 'punto--ok' : 'punto--mal'}`;
  $('texto-red').textContent = texto;
}

function pintarLatido() {
  if (ultimoLatido) {
    const segundos = Math.round((Date.now() - ultimoLatido) / 1000);
    $('texto-latido').textContent = `Último latido: hace ${segundos} s`;
  }
}

// ---------- Escaneo y marcación ----------
async function procesar(texto) {
  const ahora = Date.now();
  // El celular sigue frente a la cámara después de marcar: ignorar la misma lectura un rato
  if (ocupado || (texto === ultimoLeido.texto && ahora - ultimoLeido.en < 5000)) {
    return;
  }
  ultimoLeido = { texto, en: ahora };

  if (!UUID.test(texto)) {
    mostrarError('Este QR no es de asistencia.');
    return;
  }

  ocupado = true;
  try {
    const marcacion = await api('api/validar', {
      cabeceras: cabeceras(),
      cuerpo: { token: texto, foto: tomarFoto() },
    });
    ultimoLatido = Date.now();   // la validación también cuenta como latido
    mostrarExito(marcacion);
    agregarReciente(marcacion.nombre, marcacion.tipo, marcacion.fechaHora);
  } catch (error) {
    mostrarError(error.mensaje);
  }
  setTimeout(() => {
    ocupado = false;
    mostrarEspera();
  }, PAUSA_TRAS_MARCAR_MS);
}

/** Un cuadro del video, chico y comprimido (~30 KB): suficiente como evidencia. */
function tomarFoto() {
  const video = $('video');
  if (!video.videoWidth) {
    return null;
  }
  const lienzo = document.createElement('canvas');
  lienzo.width = 320;
  lienzo.height = Math.round(320 * video.videoHeight / video.videoWidth);
  lienzo.getContext('2d').drawImage(video, 0, 0, lienzo.width, lienzo.height);
  return lienzo.toDataURL('image/jpeg', 0.6).split(',')[1];   // sin "data:image/jpeg;base64,"
}

function mostrarExito({ nombre, iniciales, cargo, tipo, fechaHora }) {
  const resultado = $('resultado');
  resultado.className = 'resultado resultado--exito';
  resultado.replaceChildren(
    crear('span', 'resultado__titulo', tipo === 'ENTRADA' ? 'Entrada registrada' : 'Salida registrada'),
    persona(nombre, iniciales, cargo),
    crear('span', 'resultado__hora', horaConSegundos(fechaHora)),
  );
}

function persona(nombre, iniciales, cargo) {
  const caja = crear('div', 'resultado__persona');
  const datos = document.createElement('div');
  datos.append(crear('div', 'resultado__nombre', nombre),
    crear('div', 'resultado__detalle', `${cargo ?? ''} · foto guardada`));
  caja.append(crear('div', 'avatar', iniciales), datos);
  return caja;
}

function mostrarError(mensaje) {
  const resultado = $('resultado');
  resultado.className = 'resultado resultado--error';
  resultado.replaceChildren(
    crear('span', 'resultado__titulo', 'No se pudo marcar'),
    crear('span', 'resultado__mensaje', mensaje),
  );
}

function mostrarEspera() {
  const resultado = $('resultado');
  resultado.className = 'resultado';
  resultado.replaceChildren(
    crear('span', 'resultado__titulo', 'Lista para marcar'),
    crear('span', 'resultado__mensaje', 'La marcación se registra sola y toma una foto como respaldo.'),
  );
}

function agregarReciente(nombre, tipo, fechaHora) {
  const fila = document.createElement('li');
  fila.append(crear('span', null, nombre),
    crear('span', null, `${tipo === 'ENTRADA' ? 'Entrada' : 'Salida'} · ${hora(fechaHora)}`));
  $('recientes').prepend(fila);
  while ($('recientes').children.length > 5) {
    $('recientes').lastElementChild.remove();
  }
}

/** textContent, nunca innerHTML: un nombre con "<script>" se muestra como texto, no se ejecuta. */
function crear(etiqueta, clase, texto) {
  const elemento = document.createElement(etiqueta);
  if (clase) {
    elemento.className = clase;
  }
  if (texto !== undefined) {
    elemento.textContent = texto;
  }
  return elemento;
}

// ---------- Cámara ----------
async function encenderCamara() {
  const camara = localStorage.getItem(CAMARA) ?? 'user';
  $('camara').classList.toggle('camara--trasera', camara === 'environment');
  escaner = new QrScanner($('video'), (resultado) => procesar(resultado.data), {
    preferredCamera: camara,
    maxScansPerSecond: 5,
    returnDetailedScanResult: true,
  });
  try {
    await escaner.start();
    $('error-camara').hidden = true;
  } catch (error) {
    $('error-camara').textContent = 'No se pudo abrir la cámara. Revisa el permiso del navegador '
      + 'y que la página se abra por HTTPS (o localhost).';
    $('error-camara').hidden = false;
  }
}

/** Que la pantalla no se apague (Chrome/Android). Donde no existe, no pasa nada. */
async function mantenerPantallaEncendida() {
  try {
    await navigator.wakeLock?.request('screen');
  } catch {
    // sin permiso o sin soporte: se ignora
  }
}

async function cargarRecientes() {
  try {
    const registros = await api('api/hoy', { metodo: 'GET' });
    registros.slice(-5).forEach((r) => agregarReciente(r.nombre, r.tipo, r.fechaHora));
  } catch {
    // la lista es un extra: si falla, el quiosco sigue funcionando
  }
}

// ---------- Inicio ----------
let iniciado = false;
function iniciarQuiosco() {
  $('vista-config').hidden = true;
  $('vista-quiosco').hidden = false;
  encenderCamara();
  if (iniciado) {
    return;
  }
  iniciado = true;
  $('fecha').textContent = fechaLarga();
  relojEn($('reloj'));
  latirSinFallar();
  setInterval(latirSinFallar, CADA_LATIDO_MS);
  setInterval(pintarLatido, 1000);
  cargarRecientes();
  mantenerPantallaEncendida();
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') {
      mantenerPantallaEncendida();   // el bloqueo se suelta al ocultar la página
    }
  });
}

$('form-config').addEventListener('submit', guardarConfig);
$('reconfigurar').addEventListener('click', () => mostrarConfig());

if (llave()) {
  iniciarQuiosco();
} else {
  mostrarConfig();
}
