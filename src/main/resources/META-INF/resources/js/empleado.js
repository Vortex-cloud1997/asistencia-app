import { api } from './shared/api.js';
import { fechaLarga, relojEn } from './shared/tiempo.js';
import { iniciarPwa, revisarActualizacion } from './pwa.js';

const EMPRESA = 'asistencia.empresa';                    // última empresa usada; no concede acceso
const CIERRE_PENDIENTE = 'asistencia.cierrePendiente';   // salir sin conexión
const LOGO_MARCAQR = 'img/pwa/icon-192.png';
const MARGEN_OCULTAR_S = 4;          // la vigencia supera a la renovación en ≥ 5 s (lo exige el servidor)
const ESPERAS_REINTENTO_S = [5, 10, 20, 30];
const VISTAS = ['cargando', 'sin-conexion', 'sin-empresa', 'login', 'pin', 'qr'];

const $ = (id) => document.getElementById(id);
let vistaActual = 'cargando';
let ciclo = 0;             // al cambiar, las respuestas en curso se descartan
let temporizador = null;   // próxima renovación o reintento
let ocultador = null;      // oculta el QR si no llega uno nuevo a tiempo
let reintentos = 0;
let reintentar = () => iniciar();

// ---------- Utilidades ----------
function mostrar(vista) {
  vistaActual = vista;
  document.querySelector('.celular').dataset.vista = vista;
  for (const v of VISTAS) {
    $(`vista-${v}`).hidden = v !== vista;
  }
  revisarActualizacion();
}

function nuevoCiclo() {
  ciclo++;
  clearTimeout(temporizador);
  clearTimeout(ocultador);
  return ciclo;
}

function leer(clave) {
  try { return localStorage.getItem(clave); } catch { return null; }
}

function guardar(clave, valor) {
  try {
    if (valor === null) localStorage.removeItem(clave); else localStorage.setItem(clave, valor);
  } catch { /* almacenamiento no disponible: se sigue sin recordar */ }
}

const empresaDelEnlace = () => new URLSearchParams(location.search).get('empresa');

function aplicarIdentidad(empresa) {
  const logo = empresa?.logoPath || LOGO_MARCAQR;
  $('login-logo').src = logo;
  $('qr-logo').src = logo;
  const nombre = empresa?.name ?? 'MarcaQR';
  $('login-empresa').textContent = nombre;
  $('encabezado-empresa').textContent = nombre;
  const raiz = document.querySelector('.celular');
  if (/^#[0-9a-f]{6}$/i.test(empresa?.primaryColor ?? '')) {
    raiz.style.setProperty('--acento', empresa.primaryColor);
  } else {
    raiz.style.removeProperty('--acento');
  }
}

function ocultarQr() {
  $('qr-modulos').setAttribute('d', '');
  $('bloque-qr').hidden = true;
}

function limpiarDatosPersonales() {
  for (const id of ['iniciales', 'nombre', 'cargo', 'codigo-empleado']) {
    $(id).textContent = '';
  }
  ocultarQr();
}

function errorEnLogin(mensaje) {
  $('error-login').textContent = mensaje ?? '';
  $('error-login').hidden = !mensaje;
}

// ---------- Inicio, regreso y conexión ----------
/** Valida con el servidor antes de mostrar datos personales o un QR. */
async function iniciar() {
  const mio = nuevoCiclo();
  limpiarDatosPersonales();
  mostrar('cargando');
  try {
    if (leer(CIERRE_PENDIENTE)) {
      await api('api/salir');   // completa un cierre hecho sin conexión
      guardar(CIERRE_PENDIENTE, null);
      if (mio === ciclo) await prepararLogin();
      return;
    }
    const perfil = await api('api/yo', { metodo: 'GET' });
    // En segundo plano (p. ej. recargada por una actualización) no se muestra la credencial:
    // se queda en «cargando» y visibilitychange la reinicia al volver
    if (mio === ciclo && !document.hidden) entrar(perfil);
  } catch (error) {
    if (mio !== ciclo) return;
    if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
      await prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
    } else {
      sinConexion(iniciar);
    }
  }
}

function sinConexion(accion) {
  nuevoCiclo();
  limpiarDatosPersonales();
  reintentar = accion;
  $('aviso-cierre').hidden = !leer(CIERRE_PENDIENTE);
  mostrar('sin-conexion');
  const espera = ESPERAS_REINTENTO_S[Math.min(reintentos, ESPERAS_REINTENTO_S.length - 1)];
  reintentos++;
  $('texto-reintento').textContent = `Volveremos a intentar en ${espera} s.`;
  temporizador = setTimeout(() => reintentar(), espera * 1000);
}

// ---------- Ingreso ----------
/** Presenta el ingreso de la empresa del enlace o de la última usada; nunca elige otra. */
async function prepararLogin(mensaje = null) {
  const mio = nuevoCiclo();
  limpiarDatosPersonales();
  const codigo = empresaDelEnlace() ?? leer(EMPRESA);
  if (!codigo) {
    aplicarIdentidad(null);
    mostrar('sin-empresa');
    return;
  }
  try {
    const empresa = await api(`api/empresas/${encodeURIComponent(codigo)}`, { metodo: 'GET' });
    if (mio !== ciclo) return;
    aplicarIdentidad(empresa);
    guardar(EMPRESA, empresa.code);
    reintentos = 0;
    errorEnLogin(mensaje);
    mostrar('login');
  } catch (error) {
    if (mio !== ciclo) return;
    if (error.estado === 404) {
      if (codigo === leer(EMPRESA)) guardar(EMPRESA, null);
      aplicarIdentidad(null);
      $('texto-sin-empresa').textContent = 'El enlace de tu empresa no es válido. Pide uno nuevo.';
      mostrar('sin-empresa');
    } else {
      sinConexion(() => prepararLogin(mensaje));
    }
  }
}

async function ingresar(evento) {
  evento.preventDefault();
  const boton = evento.submitter;
  boton.disabled = true;
  errorEnLogin(null);
  try {
    const perfil = await api('api/login', {
      cuerpo: { empresa: leer(EMPRESA) ?? empresaDelEnlace(), codigo: $('codigo').value.trim(), pin: $('pin').value },
    });
    guardar(CIERRE_PENDIENTE, null);   // el nuevo ingreso ya reemplazó a la sesión anterior
    $('pin').value = '';
    entrar(perfil);
  } catch (error) {
    errorEnLogin(error.estado === 0 ? 'No pudimos conectar con el servidor. Intenta nuevamente.' : error.mensaje);
  } finally {
    boton.disabled = false;
  }
}

function entrar(perfil) {
  nuevoCiclo();
  aplicarIdentidad(perfil.empresa);
  guardar(EMPRESA, perfil.empresa.code);
  $('iniciales').textContent = perfil.iniciales;
  $('nombre').textContent = perfil.nombre;
  $('cargo').textContent = perfil.cargo ?? '';
  $('codigo-empleado').textContent = `Cód. ${perfil.codigo}`;

  // Un enlace de otra empresa no mezcla identidades: se mantiene la sesión abierta
  const enlace = empresaDelEnlace();
  const otra = enlace && enlace !== perfil.empresa.code;
  $('aviso-otra-empresa').hidden = !otra;
  if (otra) {
    $('texto-otra-empresa').textContent =
      `Tienes una sesión abierta en ${perfil.empresa.name}. Para ingresar a otra empresa, primero sal.`;
  }

  reintentos = 0;
  if (perfil.cambiarPin) {   // PIN temporal: el servidor no entrega QR hasta que defina el suyo
    errorEnPin(null);
    mostrar('pin');
    return;
  }
  mostrar('qr');
  refrescar();
}

function errorEnPin(mensaje) {
  $('error-pin').textContent = mensaje ?? '';
  $('error-pin').hidden = !mensaje;
}

async function definirPin(evento) {
  evento.preventDefault();
  const pin = $('pin-nuevo').value;
  if (!/^\d{4}$/.test(pin)) {
    errorEnPin('El PIN debe tener 4 dígitos.');
    return;
  }
  if (pin !== $('pin-confirmacion').value) {
    errorEnPin('Los PIN no coinciden.');
    return;
  }
  const boton = evento.submitter;
  boton.disabled = true;
  try {
    await api('api/pin', { cuerpo: { pin } });
    $('form-pin').reset();
    iniciar();   // vuelve a pedir el perfil: ya sin PIN temporal, muestra el QR
  } catch (error) {
    if (error.estado === 401) {
      await prepararLogin(error.mensaje);
    } else {
      errorEnPin(error.estado === 0 ? 'No pudimos conectar con el servidor. Intenta nuevamente.' : error.mensaje);
    }
  } finally {
    boton.disabled = false;
  }
}

async function salir() {
  nuevoCiclo();
  limpiarDatosPersonales();
  guardar(CIERRE_PENDIENTE, '1');
  mostrar('cargando');
  try {
    await api('api/salir');
    guardar(CIERRE_PENDIENTE, null);
    await prepararLogin();
  } catch {
    sinConexion(iniciar);   // iniciar() completa el cierre antes de cualquier otra cosa
  }
}

// ---------- QR ----------
/** Cada pedido de token también revisa la red; el servidor indica cuándo pedir el siguiente. */
async function refrescar() {
  if (document.hidden || vistaActual !== 'qr') {
    return;
  }
  clearTimeout(temporizador);
  const mio = ciclo;
  try {
    const respuesta = await api('api/qr/token');
    if (mio !== ciclo) return;
    reintentos = 0;
    pintar(respuesta);
    programar(respuesta.renovarEnSegundos);
  } catch (error) {
    if (mio !== ciclo) return;
    if (error.motivo === 'PIN_TEMPORAL') {
      iniciar();   // le restablecieron el PIN con la sesión abierta: debe definir uno nuevo
    } else if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
      await prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
    } else {
      sinConexion(iniciar);
    }
  }
}

function programar(segundos) {
  $('ultima-revision').textContent = `Se renueva en ${segundos} s`;
  animarBarra(segundos * 1000);
  temporizador = setTimeout(refrescar, segundos * 1000);
}

function pintar({ token, estadoRed, renovarEnSegundos }) {
  const fuera = estadoRed === 'FUERA_DE_RED';
  clearTimeout(ocultador);
  $('bloque-fuera').hidden = !fuera;
  if (fuera) {
    ocultarQr();
  } else {
    dibujarQr(token);
    $('bloque-qr').hidden = false;
    // Si el siguiente no llega a tiempo, no se queda en pantalla un QR vencido
    ocultador = setTimeout(ocultarQr, (renovarEnSegundos + MARGEN_OCULTAR_S) * 1000);
  }
  $('indicacion').textContent = fuera
    ? 'Si ya cambiaste al Wi-Fi, vuelve a esta pantalla y se actualiza sola.'
    : 'Muestra este código a la tablet de la entrada.';

  const textos = {
    EN_RED: ['aviso--exito', 'Conectado a la red de la empresa'],
    SIN_REFERENCIA: ['aviso--neutro', 'Muestra tu código a la tablet para marcar'],
    FUERA_DE_RED: ['aviso--naranja', 'Conectado a una red externa (datos móviles u otro Wi-Fi)'],
  };
  const [clase, texto] = textos[estadoRed];
  $('estado-red').className = `aviso ${clase}`;
  $('estado-red').textContent = texto;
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

// ---------- Ciclo de vida ----------
document.addEventListener('visibilitychange', () => {
  if (document.hidden) {
    // En segundo plano no se piden tokens ni queda un QR en pantalla
    if (vistaActual === 'qr') {
      nuevoCiclo();
      limpiarDatosPersonales();
      mostrar('cargando');
    }
  } else if (vistaActual === 'cargando' || vistaActual === 'sin-conexion') {
    reintentos = 0;
    iniciar();
  }
});
window.addEventListener('online', () => {
  if (vistaActual === 'sin-conexion') {
    reintentos = 0;
    reintentar();
  }
});
window.addEventListener('offline', () => {
  if (vistaActual === 'qr') sinConexion(iniciar);
});
navigator.connection?.addEventListener('change', () => {   // solo Chrome
  if (vistaActual === 'qr') refrescar();
});

$('form-login').addEventListener('submit', ingresar);
$('form-pin').addEventListener('submit', definirPin);
$('salir-pin').addEventListener('click', salir);
$('salir').addEventListener('click', salir);
$('cambiar-empresa').addEventListener('click', salir);   // al salir, se presenta la empresa del enlace
$('reintentar').addEventListener('click', refrescar);
$('reintentar-conexion').addEventListener('click', () => { reintentos = 0; reintentar(); });
$('fecha').textContent = fechaLarga();
relojEn($('reloj'));

iniciarPwa({
  // Se actualiza solo cuando no hay un QR en pantalla ni un PIN a medio escribir
  esMomentoSeguro: () => vistaActual !== 'qr' && !(vistaActual === 'login' && $('pin').value)
    && !(vistaActual === 'pin' && $('pin-nuevo').value),
  antesDeActualizar: () => {
    nuevoCiclo();
    limpiarDatosPersonales();
    mostrar('cargando');
  },
});
guardar('asistencia.perfil', null);   // versiones anteriores guardaban el perfil en el dispositivo
api('api/version', { metodo: 'GET' })
  .then(({ version }) => { $('version').textContent = `v·${version}`; })
  .catch(() => {});
iniciar();
