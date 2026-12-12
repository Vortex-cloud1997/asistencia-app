import { guardar, leer } from '../shared/almacen.js';
import { api } from '../shared/api.js';

const EMPRESA = 'asistencia.empresa';                    // última empresa usada; no concede acceso
const CIERRE_PENDIENTE = 'asistencia.cierrePendiente';   // salir sin conexión
const PERFIL_ANTIGUO = 'asistencia.perfil';              // versiones anteriores guardaban el perfil aquí

/** Regla del PIN propio. Devuelve el problema, o null si está bien (el servidor valida el resto). */
export function problemaDePin(pin, confirmacion) {
  if (!/^\d{4}$/.test(pin)) {
    return 'El PIN debe tener 4 dígitos.';
  }
  if (pin !== confirmacion) {
    return 'Los PIN no coinciden.';
  }
  return null;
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
    return this.llamar('api/login', { cuerpo: { empresa: this.empresaGuardada ?? this.empresaDelEnlace, codigo, pin } });
  }
  definirPin(pin) { return this.llamar('api/pin', { cuerpo: { pin } }); }
  salir() { return this.llamar('api/salir'); }
  token() { return this.llamar('api/qr/token'); }
  version() { return this.llamar('api/version', { metodo: 'GET' }); }
}
