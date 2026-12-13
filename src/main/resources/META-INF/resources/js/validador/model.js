import { guardar, leer } from '../shared/almacen.js';
import { api } from '../shared/api.js';

const LLAVE = 'asistencia.llaveEquipo';
const CAMARA = 'asistencia.camara';
export { esTokenDeAsistencia } from '../shared/qr.js';

/** Configuración de la tablet (guardada solo en este equipo) y llamadas a la API con su llave. */
export class ValidadorModel {
  constructor(llamar = api) {
    this.llamar = llamar;
  }

  get llave() {
    return leer(LLAVE);
  }

  get camara() {
    return leer(CAMARA) ?? 'user';
  }

  configurar(llave, camara) {
    guardar(LLAVE, llave);
    guardar(CAMARA, camara);
  }

  latir() {
    return this.llamar('api/latido', { cabeceras: this.#cabeceras() });
  }

  validar(token, foto) {
    return this.llamar('api/validar', { cabeceras: this.#cabeceras(), cuerpo: { token, foto } });
  }

  #cabeceras() {
    return { 'X-Llave-Equipo': this.llave };
  }
}
