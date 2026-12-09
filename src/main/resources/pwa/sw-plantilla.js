// Plantilla del service worker de MarcaQR. El servidor antepone VERSION y ARCHIVOS.
// Solo guarda la interfaz genérica del empleado; la API siempre va a la red.

const CACHE = `marcaqr-${VERSION}`;
const ALCANCE = new URL(self.registration.scope).pathname;          // p. ej. /asistencia/
const URLS = new Set(ARCHIVOS.map((a) => new URL(a, self.registration.scope).href));
const ENTRADA = new URL('index.html', self.registration.scope).href;

const esEntrada = (url) => url.pathname === ALCANCE || url.pathname === `${ALCANCE}index.html`;

// Paquete completo o nada: si falla un archivo, la instalación falla y sigue la versión anterior
self.addEventListener('install', (evento) => {
  evento.waitUntil(
    caches.open(CACHE).then((cache) =>
      cache.addAll(ARCHIVOS.map((archivo) => new Request(archivo, { cache: 'reload' })))),
  );
});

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

// La versión nueva se activa solo cuando el empleado toca «Actualizar»
self.addEventListener('message', (evento) => {
  if (evento.data === 'ACTIVAR') {
    self.skipWaiting();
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
