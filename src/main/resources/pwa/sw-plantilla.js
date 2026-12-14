// Plantilla del service worker de MarcaQR. El servidor antepone VERSION y ARCHIVOS.
// Solo guarda la interfaz genérica del empleado; la API siempre va a la red.

const CACHE = `marcaqr-${VERSION}`;
const ALCANCE = new URL(self.registration.scope).pathname;          // p. ej. /asistencia/
const URLS = new Set(ARCHIVOS.map((a) => new URL(a, self.registration.scope).href));
const ENTRADA = new URL('index.html', self.registration.scope).href;

const esEntrada = (url) => url.pathname === ALCANCE || url.pathname === `${ALCANCE}index.html`;

// Paquete completo o nada: si falla un archivo, la instalación falla y sigue la versión anterior.
// No pide todo de golpe (un proxy con límite de peticiones respondería 429 y la versión nueva nunca
// llegaría): descarga de a pocos, reintenta lo pasajero y recién al final guarda en la caché.
const SIMULTANEOS = 4;
const REINTENTOS = 4;   // esperas de 0,5 · 1 · 2 · 4 s, o lo que pida Retry-After (máx. 10 s)

self.addEventListener('install', (evento) => {
  evento.waitUntil(instalar());
});

async function instalar() {
  const respuestas = new Map();
  const pendientes = [...ARCHIVOS];
  const descargarSiguientes = async () => {
    while (pendientes.length) {
      const archivo = pendientes.shift();
      respuestas.set(archivo, await descargar(archivo));
    }
  };
  await Promise.all(Array.from({ length: SIMULTANEOS }, descargarSiguientes));
  try {
    const cache = await caches.open(CACHE);
    await Promise.all(ARCHIVOS.map((archivo) => cache.put(archivo, respuestas.get(archivo))));
  } catch (error) {
    await caches.delete(CACHE);   // sin cachés a medias
    throw error;
  }
}

/** 429, 5xx y fallas de red se reintentan; cualquier otra respuesta mala falla de inmediato. */
async function descargar(archivo) {
  let anterior = null;
  for (let intento = 0; intento <= REINTENTOS; intento++) {
    if (intento > 0) {
      await new Promise((listo) => { setTimeout(listo, espera(anterior, intento)); });
    }
    let respuesta;
    try {
      respuesta = await fetch(new Request(archivo, { cache: 'reload' }));
    } catch {
      anterior = null;   // sin red por un momento
      continue;
    }
    if (respuesta.ok) {
      return respuesta;
    }
    if (respuesta.status !== 429 && respuesta.status < 500) {
      break;
    }
    anterior = respuesta;
  }
  throw new Error(`MarcaQR: no se pudo descargar ${archivo}`);
}

function espera(respuesta, intento) {
  const segundos = Number(respuesta?.headers.get('Retry-After'));
  return segundos > 0 ? Math.min(segundos, 10) * 1000 : 500 * 2 ** (intento - 1);
}

// Solo borra cachés propias de versiones anteriores
self.addEventListener('activate', (evento) => {
  evento.waitUntil((async () => {
    for (const nombre of await caches.keys()) {
      if (nombre.startsWith('marcaqr-') && nombre !== CACHE) {
        await caches.delete(nombre);
      }
    }
    await self.clients.claim();
  })());
});

// La página decide cuándo activar la versión nueva (en un momento seguro) y pregunta cuál es esta
self.addEventListener('message', (evento) => {
  if (evento.data === 'ACTIVAR') {
    self.skipWaiting();
  } else if (evento.data === 'VERSION') {
    evento.ports[0]?.postMessage(VERSION);
  }
});

self.addEventListener('fetch', (evento) => {
  const pedido = evento.request;
  if (pedido.method !== 'GET') {
    return;
  }
  const url = new URL(pedido.url);
  if (url.origin !== self.location.origin) {
    return;
  }

  // Navegación: solo la entrada del empleado (con o sin ?empresa=). Validador y supervisor no se tocan.
  if (pedido.mode === 'navigate') {
    if (esEntrada(url)) {
      evento.respondWith(desdeCache(ENTRADA, pedido));
    }
    return;
  }

  // Archivos de la lista, y solo para la página del empleado (el validador comparte el CSS)
  if (!url.search && URLS.has(url.href)) {
    evento.respondWith((async () => {
      const cliente = evento.clientId ? await self.clients.get(evento.clientId) : null;
      return cliente && esEntrada(new URL(cliente.url)) ? desdeCache(url.href, pedido) : fetch(pedido);
    })());
  }
});

async function desdeCache(clave, pedido) {
  const cache = await caches.open(CACHE);
  return (await cache.match(clave)) ?? fetch(pedido);
}
