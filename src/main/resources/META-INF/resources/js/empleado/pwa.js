/**
 * Registro del service worker, actualización automática y ayuda de instalación.
 * La versión nueva se descarga en segundo plano y se aplica sola, pero solo en un momento seguro:
 * nunca mientras el empleado muestra su QR.
 */
const AYUDA_DESCARTADA = 'asistencia.ayudaInstalacionDescartada';
/** Si la versión nueva no toma el control en este tiempo, se recarga igual: nunca queda en «Actualizando…». */
export const ESPERA_ACTIVACION_MS = 3_000;
const $ = (id) => document.getElementById(id);

const instalada = () => matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
const esIphone = () => /iPhone|iPad|iPod/.test(navigator.userAgent);

let registro = null;
let pendiente = null;      // 'activar': hay versión nueva en espera · 'recargar': otra ventana ya la activó
let aplicando = false;
let esSeguro = () => false;
let antesDeAplicar = () => {};

export function iniciarPwa({ esMomentoSeguro, antesDeActualizar }) {
  esSeguro = esMomentoSeguro;
  antesDeAplicar = antesDeActualizar;
  prepararInstalacion();
  if (!('serviceWorker' in navigator)) {
    return;
  }
  let habiaControlador = Boolean(navigator.serviceWorker.controller);

  navigator.serviceWorker.register('sw.js', { updateViaCache: 'none' }).then((reg) => {
    registro = reg;
    if (reg.waiting && navigator.serviceWorker.controller) {
      marcar('activar');
    }
    reg.addEventListener('updatefound', () => {
      const nuevo = reg.installing;
      nuevo?.addEventListener('statechange', () => {
        if (nuevo.state === 'installed' && navigator.serviceWorker.controller) {
          marcar('activar');
        }
      });
    });
    // Al volver a la app se revisa si hay una versión nueva
    document.addEventListener('visibilitychange', () => {
      if (!document.hidden) reg.update().catch(() => {});
    });
  }).catch(() => { /* sin service worker la app sigue funcionando desde la red */ });

  navigator.serviceWorker.addEventListener('controllerchange', () => {
    if (!habiaControlador) {   // primera instalación: no es una actualización
      habiaControlador = true;
      return;
    }
    if (aplicando) {
      location.reload();
    } else {
      marcar('recargar');      // otra ventana la activó; esta recarga en su propio momento seguro
    }
  });
}

/**
 * Al abrir la app, antes de mostrar nada: si una versión nueva ya se descargó y espera, se activa y se recarga.
 * Así basta con abrir la app después de un despliegue (no hace falta mandarla a segundo plano).
 *
 * @returns true si va a recargar (la página no debe arrancar)
 */
export async function actualizarAlAbrir(esperaMs = ESPERA_ACTIVACION_MS) {
  if (!('serviceWorker' in navigator) || !navigator.serviceWorker.controller) {
    return false;
  }
  const reg = await navigator.serviceWorker.getRegistration().catch(() => null);
  if (!reg?.waiting) {
    return false;
  }
  const activada = new Promise((listo) => {
    navigator.serviceWorker.addEventListener('controllerchange', listo, { once: true });
  });
  reg.waiting.postMessage('ACTIVAR');
  await Promise.race([activada, new Promise((listo) => { setTimeout(listo, esperaMs); })]);
  location.reload();
  return true;
}

/** La versión del código que está usando este teléfono (la VERSION de su service worker), o null. */
export function versionLocal(esperaMs = 2000) {
  const sw = navigator.serviceWorker?.controller;
  if (!sw) {
    return Promise.resolve(null);
  }
  return new Promise((resolver) => {
    const canal = new MessageChannel();
    canal.port1.onmessage = ({ data }) => resolver(typeof data === 'string' ? data : null);
    sw.postMessage('VERSION', [canal.port2]);
    setTimeout(() => resolver(null), esperaMs);   // un service worker anterior a esta función no responde
  });
}

/** Pide al navegador que busque ya una versión nueva (por ejemplo, si el servidor dice que la de aquí es vieja). */
export function buscarActualizacion() {
  registro?.update().catch(() => {});
}

/** El presentador del empleado lo llama cada vez que cambia de pantalla. */
export function revisarActualizacion() {
  if (!pendiente || aplicando || !esSeguro()) {
    return;
  }
  aplicando = true;
  antesDeAplicar();            // detiene pedidos y muestra «Actualizando tu credencial…»
  if (pendiente === 'activar' && registro?.waiting) {
    registro.waiting.postMessage('ACTIVAR');   // recarga en controllerchange
    setTimeout(() => location.reload(), ESPERA_ACTIVACION_MS);   // por si controllerchange no llega
  } else {
    location.reload();
  }
}

function marcar(tipo) {
  pendiente = tipo;
  revisarActualizacion();
}

// ---------- Instalación opcional ----------
function prepararInstalacion() {
  if (instalada()) {
    return;
  }
  let pedido = null;
  window.addEventListener('beforeinstallprompt', (evento) => {   // Android/Chrome; puede no ocurrir nunca
    evento.preventDefault();
    pedido = evento;
    $('instalar').hidden = false;
    $('ayuda-instalacion').hidden = false;
  });
  $('instalar').addEventListener('click', async () => {
    if (!pedido) return;
    pedido.prompt();
    await pedido.userChoice.catch(() => null);
    pedido = null;
    $('ayuda-instalacion').hidden = true;
  });
  window.addEventListener('appinstalled', () => { $('ayuda-instalacion').hidden = true; });

  let descartada = false;
  try { descartada = Boolean(localStorage.getItem(AYUDA_DESCARTADA)); } catch { /* sin almacenamiento */ }
  if (esIphone() && !descartada) {
    $('texto-ayuda-iphone').hidden = false;
    $('ayuda-instalacion').hidden = false;
  }
  $('descartar-ayuda').addEventListener('click', () => {
    try { localStorage.setItem(AYUDA_DESCARTADA, '1'); } catch { /* sin almacenamiento */ }
    $('ayuda-instalacion').hidden = true;
  });
}
