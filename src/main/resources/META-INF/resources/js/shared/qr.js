const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Los QR de asistencia traen un UUID; cualquier otro QR se rechaza sin llamar al servidor. */
export const esTokenDeAsistencia = (texto) => UUID.test(texto);

/**
 * Dibuja un QR como un solo <path> SVG. Usa qrcode-generator (vendor/qrcode.js), cargado como script clásico
 * antes del módulo: la página debe incluirlo.
 */
export function dibujarQr(svg, path, texto) {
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
  svg.setAttribute('viewBox', `0 0 ${n} ${n}`);
  path.setAttribute('d', d);
}

export function borrarQr(path) {
  path.setAttribute('d', '');
}
