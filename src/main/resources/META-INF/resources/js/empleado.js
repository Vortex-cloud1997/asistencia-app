import { api } from './api.js';
import { fechaLarga, relojEn } from './tiempo.js';

const PERFIL = 'asistencia.perfil';
const EMPRESA = 'asistencia.empresa';
const CADA_VERDE_MS = 8000;     // antes de que venza el token
const CADA_NARANJA_MS = 5000;   // fuera de la red se revisa más seguido

const $ = (id) => document.getElementById(id);
let temporizador = null;
let pidiendo = false;

function mostrar(vista) {
  $('vista-login').hidden = vista !== 'login';
  $('vista-qr').hidden = vista !== 'qr';
}

function perfilGuardado() {
  try {
    return JSON.parse(localStorage.getItem(PERFIL));
  } catch {
    return null;
  }
}

/** La del enlace (?empresa=) o la última usada. No concede acceso: lo valida el servidor. */
function empresaActual() {
  return new URLSearchParams(location.search).get('empresa') ?? localStorage.getItem(EMPRESA);
}

async function ingresar(evento) {
  evento.preventDefault();
  const boton = evento.submitter;
  boton.disabled = true;
  $('error-login').hidden = true;
  try {
    const empresa = empresaActual();
    if (!empresa) {
      throw { mensaje: 'Abre el enlace que te dio tu empresa para ingresar.' };
    }
    const perfil = await api('api/login', {
      cuerpo: { empresa, codigo: $('codigo').value.trim(), pin: $('pin').value },
    });
    localStorage.setItem(EMPRESA, empresa);
    localStorage.setItem(PERFIL, JSON.stringify(perfil));
    $('pin').value = '';
    entrar(perfil);
  } catch (error) {
    $('error-login').textContent = error.mensaje;
    $('error-login').hidden = false;
  } finally {
    boton.disabled = false;
  }
}

function entrar(perfil) {
  $('iniciales').textContent = perfil.iniciales;
  $('nombre').textContent = perfil.nombre;
  $('cargo').textContent = perfil.cargo ?? '';
  $('codigo-empleado').textContent = `Cód. ${perfil.codigo}`;
  mostrar('qr');
  refrescar();
}

async function salir() {
  clearTimeout(temporizador);
  await api('api/salir').catch(() => {});   // aunque falle, se sale localmente
  localStorage.removeItem(PERFIL);
  mostrar('login');
}

/** Cada pedido de token también revisa la red. */
async function refrescar() {
  if (pidiendo || $('vista-qr').hidden) {
    return;
  }
  pidiendo = true;
  clearTimeout(temporizador);
  let siguiente = CADA_VERDE_MS;

  try {
    const respuesta = await api('api/qr/token');
    pintar(respuesta);
    if (respuesta.estadoRed === 'FUERA_DE_RED') {
      siguiente = CADA_NARANJA_MS;
    }
  } catch (error) {
    if (error.estado === 401) {   // sin sesión, vencida, reemplazada o revocada
      pidiendo = false;
      localStorage.removeItem(PERFIL);
      mostrar('login');
      if (error.motivo !== 'SESION_INVALIDA') {
        $('error-login').textContent = error.mensaje;
        $('error-login').hidden = false;
      }
      return;
    }
    if (error.motivo === 'EMPLEADO_INACTIVO') {   // reintentar no sirve
      pidiendo = false;
      pintarError(error.mensaje);
      $('ultima-revision').textContent = '';
      return;
    }
    pintarError(error.mensaje);
    siguiente = CADA_NARANJA_MS;
  }

  pidiendo = false;
  $('ultima-revision').textContent = `Se renueva en ${siguiente / 1000} s`;
  animarBarra(siguiente);
  temporizador = setTimeout(refrescar, siguiente);
}

function pintar({ token, estadoRed }) {
  const fuera = estadoRed === 'FUERA_DE_RED';
  $('bloque-fuera').hidden = !fuera;
  $('bloque-qr').hidden = fuera;
  if (!fuera) {
    dibujarQr(token);
  }
  $('indicacion').textContent = fuera
    ? 'Si ya cambiaste al Wi-Fi, vuelve a esta pantalla y se actualiza sola.'
    : 'Muestra este código a la tablet de la entrada.';

  const estado = $('estado-red');
  const textos = {
    EN_RED: ['aviso--exito', 'Conectado a la red de la empresa'],
    SIN_REFERENCIA: ['aviso--neutro', 'Muestra tu código a la tablet para marcar'],
    FUERA_DE_RED: ['aviso--naranja', 'Conectado a una red externa (datos móviles u otro Wi-Fi)'],
  };
  const [clase, texto] = textos[estadoRed];
  estado.className = `aviso ${clase}`;
  estado.textContent = texto;
}

function pintarError(mensaje) {
  $('bloque-qr').hidden = true;
  $('bloque-fuera').hidden = true;
  $('estado-red').className = 'aviso aviso--peligro';
  $('estado-red').textContent = mensaje;
}

/** QR como un solo <path> SVG. */
function dibujarQr(texto) {
  const qr = window.qrcode(0, 'M');   // 0 = tamaño automático, M = corrección de errores media
  qr.addData(texto);
  qr.make();
  const n = qr.getModuleCount();
  let d = '';
  for (let fila = 0; fila < n; fila++) {
    for (let col = 0; col < n; col++) {
      if (qr.isDark(fila, col)) {
        d += `M${col} ${fila}h1v1h-1z`;
      }
    }
  }
  $('qr').setAttribute('viewBox', `0 0 ${n} ${n}`);
  $('qr-modulos').setAttribute('d', d);
}

/** Barra de tiempo hasta el próximo refresco. */
function animarBarra(duracionMs) {
  const barra = $('barra');
  barra.style.transition = 'none';
  barra.style.width = '100%';
  barra.getBoundingClientRect();   // fuerza el reflow antes de animar
  barra.style.transition = `width ${duracionMs}ms linear`;
  barra.style.width = '0%';
}

document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'visible') {
    refrescar();   // p. ej., al volver tras cambiar de Wi-Fi
  }
});
window.addEventListener('online', refrescar);
navigator.connection?.addEventListener('change', refrescar);   // solo Chrome

$('form-login').addEventListener('submit', ingresar);
$('salir').addEventListener('click', salir);
$('reintentar').addEventListener('click', refrescar);
$('fecha').textContent = fechaLarga();
relojEn($('reloj'));

const perfil = perfilGuardado();
if (perfil) {
  entrar(perfil);   // si la cookie venció, el token da 401
} else {
  mostrar('login');
}
