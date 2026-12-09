// Procedimiento correctivo (asistencia.pwa.service-worker=false): reemplaza al service worker
// instalado, borra sus cachés, se desinstala y recarga las páginas abiertas desde la red.

self.addEventListener('install', () => self.skipWaiting());

self.addEventListener('activate', (evento) => {
  evento.waitUntil((async () => {
    for (const nombre of await caches.keys()) {
      if (nombre.startsWith('marcaqr-')) {
        await caches.delete(nombre);
      }
    }
    await self.registration.unregister();
    for (const cliente of await self.clients.matchAll({ type: 'window' })) {
      cliente.navigate(cliente.url);
    }
  })());
});
