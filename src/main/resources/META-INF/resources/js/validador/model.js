import { guardar, leer } from '../shared/almacen.js';
import { api } from '../shared/api.js';

const LLAVE = 'asistencia.llaveEquipo';
const CAMARA = 'asistencia.camara';
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Los QR de asistencia traen un UUID; cualquier otro QR se rechaza sin llamar al servidor. */
export const esTokenDeAsistencia = (texto) => UUID.test(texto);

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
