import { guardar, leer } from '../shared/almacen.js';
import { ESPERA_INGRESO_MS, ESPERA_TOKEN_MS, api } from '../shared/api.js';

export { problemaDePin } from '../shared/pin.js';

const EMPRESA = 'asistencia.escritorio.empresa';   // última empresa usada en esta PC; no concede acceso

/** Lo que recuerda la PC y las llamadas a /api/escritorio. No sabe que existe una pantalla. */
export class EscritorioModel {
  constructor({ busqueda = '', llamar = api } = {}) {
    this.enlace = new URLSearchParams(busqueda).get('empresa');
    this.llamar = llamar;
  }

  get empresaDelEnlace() {
    return this.enlace;
  }

  get empresaGuardada() {
    return leer(EMPRESA);
  }

  set empresaGuardada(codigo) {
    guardar(EMPRESA, codigo);
  }

  perfil() { return this.llamar('api/escritorio/yo', { metodo: 'GET' }); }
  empresa(codigo) { return this.llamar(`api/empresas/${encodeURIComponent(codigo)}`, { metodo: 'GET' }); }
  ingresar(codigo, pin) {
    return this.llamar('api/escritorio/login',
      { cuerpo: { empresa: this.empresaDelEnlace ?? this.empresaGuardada, codigo, pin }, esperaMs: ESPERA_INGRESO_MS });
  }
  definirPin(pin) { return this.llamar('api/escritorio/pin', { cuerpo: { pin }, esperaMs: ESPERA_INGRESO_MS }); }
  salir() { return this.llamar('api/escritorio/salir'); }
  qr() { return this.llamar('api/escritorio/qr', { esperaMs: ESPERA_TOKEN_MS }); }
}
