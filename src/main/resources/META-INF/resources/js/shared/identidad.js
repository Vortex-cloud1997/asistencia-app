import { porId } from './dom.js';

const LOGO_MARCAQR = 'img/pwa/icon-192.png';

/**
 * Logo, nombre y color de la empresa en las pantallas del empleado (celular y PC). Sin empresa, la marca
 * MarcaQR. Espera los ids login-logo, qr-logo, login-empresa y encabezado-empresa, y la clase .celular.
 */
export function aplicarIdentidad(empresa) {
  const logo = empresa?.logoPath || LOGO_MARCAQR;
  porId('login-logo').src = logo;
  porId('qr-logo').src = logo;
  const nombre = empresa?.name ?? 'MarcaQR';
  porId('login-empresa').textContent = nombre;
  porId('encabezado-empresa').textContent = nombre;
  const raiz = document.querySelector('.celular');
  if (/^#[0-9a-f]{6}$/i.test(empresa?.primaryColor ?? '')) {
    raiz.style.setProperty('--acento', empresa.primaryColor);
  } else {
    raiz.style.removeProperty('--acento');
  }
}
