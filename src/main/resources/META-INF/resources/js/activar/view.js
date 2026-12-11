import { aviso, porId } from '../shared/dom.js';

/** Vista pasiva: muestra lo que le dicen y avisa de los eventos. No decide nada ni llama a la API. */
export class ActivarView {
  alGuardar(manejador) {
    porId('form-activar').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador(porId('contrasena').value, porId('confirmacion').value);
    });
  }

  mostrarError(mensaje) {
    aviso(porId('error'), mensaje);
  }

  deshabilitarFormulario() {
    porId('form-activar').querySelector('button').disabled = true;
  }

  mostrarListo() {
    porId('vista-formulario').hidden = true;
    porId('vista-lista').hidden = false;
  }
}
