import { guardar, leer } from '../shared/almacen.js';
import {
  ESPERA_CON_FOTO_MS, ESPERA_INGRESO_MS, ESPERA_TOKEN_MS, api,
} from '../shared/api.js';

const EMPRESA = 'asistencia.empresa';                    // última empresa usada; no concede acceso
const CIERRE_PENDIENTE = 'asistencia.cierrePendiente';   // salir sin conexión
const PERFIL_ANTIGUO = 'asistencia.perfil';              // versiones anteriores guardaban el perfil aquí

export { problemaDePin } from '../shared/pin.js';

/** Recuperación de una instalación antigua: solo admite enlaces de esta misma aplicación. */
export function enlaceDeEmpresa(texto, pagina) {
  try {
    const base = new URL('./', pagina);
    const enlace = new URL(texto.trim());
    const empresa = enlace.searchParams.get('empresa');
    if (enlace.origin !== base.origin || !empresa
      || ![base.pathname, `${base.pathname}index.html`].includes(enlace.pathname)) return null;
    base.searchParams.set('empresa', empresa);
    return base.href;
  } catch {
    return null;
  }
}

/** Lo que se recuerda en el teléfono y las llamadas a la API. No sabe que existe una pantalla. */
export class EmpleadoModel {
  constructor({ busqueda = '', llamar = api } = {}) {
    this.enlace = new URLSearchParams(busqueda).get('empresa');
    this.llamar = llamar;
  }

  /** Código de empresa del enlace (?empresa=), si vino en él. */
  get empresaDelEnlace() {
    return this.enlace;
  }

  get empresaGuardada() {
    return leer(EMPRESA);
  }

  set empresaGuardada(codigo) {
    guardar(EMPRESA, codigo);
  }

  get cierrePendiente() {
    return Boolean(leer(CIERRE_PENDIENTE));
  }

  set cierrePendiente(pendiente) {
    guardar(CIERRE_PENDIENTE, pendiente ? '1' : null);
  }

  olvidarPerfilAntiguo() {
    guardar(PERFIL_ANTIGUO, null);
  }

  // ---------- API ----------
  perfil() { return this.llamar('api/yo', { metodo: 'GET' }); }
  empresa(codigo) { return this.llamar(`api/empresas/${encodeURIComponent(codigo)}`, { metodo: 'GET' }); }
  ingresar(codigo, pin) {
    return this.llamar('api/login', {
      cuerpo: { empresa: this.empresaGuardada ?? this.empresaDelEnlace, codigo, pin }, esperaMs: ESPERA_INGRESO_MS,
    });
  }
  definirPin(pin) { return this.llamar('api/pin', { cuerpo: { pin }, esperaMs: ESPERA_INGRESO_MS }); }
  salir() { return this.llamar('api/salir'); }
  token() { return this.llamar('api/qr/token', { esperaMs: ESPERA_TOKEN_MS }); }
  /** Modo escritorio. datos: { token, latitud, longitud, precisionM, foto } */
  marcar(datos) { return this.llamar('api/marcar', { cuerpo: datos, esperaMs: ESPERA_CON_FOTO_MS }); }
  /** Teletrabajo de quien marca con tablet: sin QR. datos: { latitud, longitud, precisionM, foto } */
  marcarDesdeCasa(datos) {
    return this.llamar('api/teletrabajo/marcar', { cuerpo: datos, esperaMs: ESPERA_CON_FOTO_MS });
  }
  version() { return this.llamar('api/version', { metodo: 'GET' }); }
  /** El aviso de privacidad de su empresa, ya rellenado, y si lo aceptó. */
  aviso() { return this.llamar('api/privacidad', { metodo: 'GET' }); }
  /** version: la que leyó; si la empresa publicó otra mientras tanto, 409 AVISO_CAMBIO. */
  aceptarAviso(version) { return this.llamar('api/privacidad/aceptar', { cuerpo: { version } }); }
  /** Lo mismo que ve RR. HH.: el día de hoy con sus avisos, y un mes (AAAA-MM; sin él, el actual). */
  miHoy() { return this.llamar('api/mi-asistencia/hoy', { metodo: 'GET' }); }
  miMes(mes = null) {
    return this.llamar(`api/mi-asistencia${mes ? `?mes=${encodeURIComponent(mes)}` : ''}`, { metodo: 'GET' });
  }
}
