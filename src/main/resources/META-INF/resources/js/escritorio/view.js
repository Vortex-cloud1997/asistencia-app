import { aviso, porId } from '../shared/dom.js';
import { aplicarIdentidad as pintarIdentidad } from '../shared/identidad.js';
import { borrarQr, dibujarQr } from '../shared/qr.js';
import { fechaLarga, relojEn } from '../shared/tiempo.js';

const VISTAS = ['cargando', 'sin-conexion', 'sin-empresa', 'login', 'pin', 'qr'];

/** Vista de la PC: DOM y eventos del navegador. No decide nada ni llama a la API. */
export class EscritorioView {
  // ---------- Eventos ----------
  alIngresar(manejador) {
    enviarFormulario('form-login', () => manejador(porId('codigo').value.trim(), porId('pin').value));
  }

  alDefinirPin(manejador) {
    enviarFormulario('form-pin', () => manejador(porId('pin-nuevo').value, porId('pin-confirmacion').value));
  }

  alSalir(manejador) {
    for (const id of ['salir', 'salir-pin']) {
      porId(id).addEventListener('click', () => manejador());
    }
  }

  alReintentarConexion(manejador) {
    porId('reintentar-conexion').addEventListener('click', () => manejador());
  }

  alCambiarVisibilidad(manejador) {
    document.addEventListener('visibilitychange', () => manejador(document.hidden));
  }

  alConectar(manejador) {
    window.addEventListener('online', () => manejador());
  }

  estaOculta() {
    return document.hidden;
  }

  // ---------- Pantallas ----------
  mostrar(vista) {
    document.querySelector('.celular').dataset.vista = vista;
    for (const v of VISTAS) {
      porId(`vista-${v}`).hidden = v !== vista;
    }
  }

  iniciarReloj() {
    porId('fecha').textContent = fechaLarga();
    relojEn(porId('reloj'));
  }

  aplicarIdentidad(empresa) {
    pintarIdentidad(empresa);
  }

  limpiarDatosPersonales() {
    for (const id of ['iniciales', 'nombre', 'cargo', 'codigo-empleado']) {
      porId(id).textContent = '';
    }
    this.ocultarQr();
  }

  prepararSinConexion(espera) {
    porId('texto-reintento').textContent = `Volveremos a intentar en ${espera} s.`;
  }

  mostrarTextoSinEmpresa(texto) {
    porId('texto-sin-empresa').textContent = texto;
  }

  mostrarErrorLogin(mensaje) {
    aviso(porId('error-login'), mensaje);
  }

  limpiarPin() {
    porId('pin').value = '';
  }

  mostrarErrorPin(mensaje) {
    aviso(porId('error-pin'), mensaje);
  }

  reiniciarFormPin() {
    porId('form-pin').reset();
  }

  mostrarPerfil({ iniciales, nombre, cargo, codigo }) {
    porId('iniciales').textContent = iniciales;
    porId('nombre').textContent = nombre;
    porId('cargo').textContent = cargo ?? '';
    porId('codigo-empleado').textContent = `Cód. ${codigo}`;
  }

  // ---------- QR ----------
  mostrarQr(texto) {
    dibujarQr(porId('qr'), porId('qr-modulos'), texto);
    porId('bloque-qr').hidden = false;
  }

  ocultarQr() {
    borrarQr(porId('qr-modulos'));
    porId('bloque-qr').hidden = true;
  }

  mostrarRenovacion(segundos) {
    porId('ultima-revision').textContent = `Se renueva en ${segundos} s`;
    const barra = porId('barra');
    barra.style.transition = 'none';
    barra.style.width = '100%';
    barra.getBoundingClientRect();   // fuerza el reflow antes de animar
    barra.style.transition = `width ${segundos * 1000}ms linear`;
    barra.style.width = '0%';
  }
}

/** Envía un formulario con el botón deshabilitado mientras se procesa. */
function enviarFormulario(id, procesar) {
  porId(id).addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const boton = evento.submitter;
    if (boton) boton.disabled = true;
    try {
      await procesar();
    } finally {
      if (boton) boton.disabled = false;
    }
  });
}
