import { api } from '../shared/api.js';

/** Llamadas del panel a la API. La empresa sale siempre de la sesión del servidor, nunca del enlace. */
export class PanelModel {
  constructor(llamar = api) {
    this.llamar = llamar;
  }

  // Sesión
  perfil() { return this.llamar('api/admin/me', { metodo: 'GET' }); }
  ingresar(correo, contrasena) { return this.llamar('api/admin/login', { cuerpo: { email: correo, password: contrasena } }); }
  salir() { return this.llamar('api/admin/logout'); }

  // Asistencia
  reporte(fecha) { return this.llamar(`api/admin/daily-report?date=${fecha}`, { metodo: 'GET' }); }

  // Empleados
  empleados() { return this.llamar('api/admin/employees', { metodo: 'GET' }); }
  crearEmpleado({ codigo, nombre, cargo }) {
    return this.llamar('api/admin/employees', { cuerpo: { code: codigo, name: nombre, position: cargo } });
  }
  restablecerPin(id) { return this.llamar(`api/admin/employees/${id}/reset-pin`); }
  darDeBaja(id) { return this.llamar(`api/admin/employees/${id}/deactivate`); }
  reactivar(id) { return this.llamar(`api/admin/employees/${id}/reactivate`); }
}

/** Las fotos se piden una por una, como imágenes. */
export const urlFoto = (marcacionId) => `api/admin/punches/${marcacionId}/photo`;
