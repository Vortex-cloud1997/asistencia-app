import { ESPERA_INGRESO_MS, api } from '../shared/api.js';

export const CONTRASENA_MINIMA = 10;
export const ENLACE_NO_VALIDO = 'El enlace no es válido o ya venció. Pide uno nuevo.';

/** Regla de la contraseña. Devuelve el problema, o null si está bien. Sin DOM: se prueba con node:test. */
export function problemaDeContrasena(contrasena, confirmacion) {
  if (contrasena.length < CONTRASENA_MINIMA) {
    return `La contraseña debe tener al menos ${CONTRASENA_MINIMA} caracteres.`;
  }
  if (contrasena !== confirmacion) {
    return 'Las contraseñas no coinciden.';
  }
  return null;
}

/** Estado (el token del enlace) y comunicación con la API. No sabe que existe una pantalla. */
export class ActivarModel {
  constructor(token, llamar = api) {
    this.token = token;
    this.llamar = llamar;
  }

  get tieneToken() {
    return Boolean(this.token);
  }

  activar(contrasena) {
    return this.llamar('api/admin/activate', {
      cuerpo: { token: this.token, password: contrasena }, esperaMs: ESPERA_INGRESO_MS,
    });
  }
}
