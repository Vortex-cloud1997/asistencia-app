// Procedimiento correctivo (asistencia.pwa.service-worker=false): reemplaza al service worker
// instalado, borra sus cachés y se desinstala. No recarga las páginas: al recargar volverían a
// registrar este mismo worker (bucle). La próxima apertura de la app ya viene de la red.

self.addEventListener('install', () => self.skipWaiting());

self.addEventListener('activate', (evento) => {
  evento.waitUntil((async () => {
    for (const nombre of await caches.keys()) {
      if (nombre.startsWith('marcaqr-')) {
        await caches.delete(nombre);
      }
    }
    await self.registration.unregister();
  })());
});
