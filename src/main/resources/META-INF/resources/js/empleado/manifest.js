/* Script clásico y síncrono de la cabecera: el manifiesto correcto queda enlazado antes del inicio de la app. */
(() => {
  let empresa = new URLSearchParams(location.search).get('empresa');
  if (empresa === null) {
    try { empresa = localStorage.getItem('asistencia.empresa'); } catch { /* almacenamiento no disponible */ }
  }
  const enlace = document.createElement('link');
  enlace.rel = 'manifest';
  enlace.href = empresa ? `app.webmanifest?empresa=${encodeURIComponent(empresa)}` : 'manifest.json';
  document.head.appendChild(enlace);
})();
