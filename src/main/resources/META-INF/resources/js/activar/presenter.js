import { ENLACE_NO_VALIDO, problemaDeContrasena } from './model.js';

/** Decide qué hacer con cada evento de la vista y qué mostrar. */
export class ActivarPresenter {
  constructor(vista, modelo) {
    this.vista = vista;
    this.modelo = modelo;
  }

  iniciar() {
    if (!this.modelo.tieneToken) {
      this.vista.mostrarError(ENLACE_NO_VALIDO);
      this.vista.deshabilitarFormulario();
    }
    this.vista.alGuardar((contrasena, confirmacion) => this.guardar(contrasena, confirmacion));
  }

  async guardar(contrasena, confirmacion) {
    const problema = problemaDeContrasena(contrasena, confirmacion);
    if (problema) {
      this.vista.mostrarError(problema);
      return;
    }
    try {
      await this.modelo.activar(contrasena);
      this.vista.mostrarListo();
    } catch (error) {
      this.vista.mostrarError(error.mensaje);
    }
  }
}
