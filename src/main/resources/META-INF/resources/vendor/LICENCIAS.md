# Librerías de terceros

Copiadas tal cual desde npm, para no depender de un CDN en producción.

| Archivo | Paquete | Versión | Licencia |
|---|---|---|---|
| `qrcode.js` | [qrcode-generator](https://github.com/kazuhikoarase/qrcode-generator) | 1.4.4 | MIT |
| `qr-scanner.min.js`, `qr-scanner-worker.min.js` | [qr-scanner](https://github.com/nimiq/qr-scanner) | 1.4.2 | MIT |
| `leaflet/` (`leaflet.js`, `leaflet.css`, `images/`, `LICENSE`) | [Leaflet](https://leafletjs.com) | 1.9.4 | BSD-2-Clause |

**Mapas:** el panel dibuja el mapa con las teselas de [OpenStreetMap](https://www.openstreetmap.org/copyright) (gratis, sin API key). Su [política de uso](https://operations.osmfoundation.org/policies/tiles/) pide mostrar el crédito (Leaflet lo pone en la esquina del mapa) y no hacer un uso intensivo. Si el uso crece, se cambia la URL de las teselas en `js/panel/view.js` por un proveedor con contrato.

Para actualizar: `npm pack <paquete>@<versión>` y copiar los mismos archivos.
