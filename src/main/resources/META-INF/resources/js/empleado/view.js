import { aviso, porId } from '../shared/dom.js';
import { aplicarIdentidad as pintarIdentidad } from '../shared/identidad.js';
import { borrarQr, dibujarQr } from '../shared/qr.js';
import { fechaLarga, relojEn } from '../shared/tiempo.js';

const VISTAS = ['cargando', 'sin-conexion', 'sin-empresa', 'login', 'pin', 'qr'];
const ESTADOS_RED = {
  EN_RED: ['aviso--exito', 'Conectado a la red de la empresa'],
  SIN_REFERENCIA: ['aviso--neutro', 'Muestra tu código a la tablet para marcar'],
  FUERA_DE_RED: ['aviso--naranja', 'Conectado a una red externa (datos móviles u otro Wi-Fi)'],
};

/** Vista de la credencial: DOM y eventos del navegador. No decide nada ni llama a la API. */
export class EmpleadoView {
  // ---------- Eventos ----------
  alIngresar(manejador) {
    enviarFormulario('form-login', () => manejador(porId('codigo').value.trim(), porId('pin').value));
  }

  alDefinirPin(manejador) {
    enviarFormulario('form-pin', () => manejador(porId('pin-nuevo').value, porId('pin-confirmacion').value));
  }

  alSalir(manejador) {
    for (const id of ['salir', 'salir-pin', 'cambiar-empresa']) {
      porId(id).addEventListener('click', () => manejador());
    }
  }

  alReintentarQr(manejador) {
    porId('reintentar').addEventListener('click', () => manejador());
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

  alDesconectar(manejador) {
    window.addEventListener('offline', () => manejador());
  }

  alCambiarRed(manejador) {
    navigator.connection?.addEventListener('change', () => manejador());   // solo Chrome
  }

  // ---------- Consultas ----------
  estaOculta() {
    return document.hidden;
  }

  hayPinEscrito() {
    return Boolean(porId('pin').value);
  }

  hayPinNuevoEscrito() {
    return Boolean(porId('pin-nuevo').value);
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

  mostrarVersion(version) {
    porId('version').textContent = `v·${version}`;
  }

  /** Logo, nombre y color de la empresa; sin empresa, la marca MarcaQR. */
  aplicarIdentidad(empresa) {
    pintarIdentidad(empresa);
  }

  limpiarDatosPersonales() {
    for (const id of ['iniciales', 'nombre', 'cargo', 'codigo-empleado']) {
      porId(id).textContent = '';
    }
    this.ocultarQr();
  }

  prepararSinConexion({ cierrePendiente, espera }) {
    porId('aviso-cierre').hidden = !cierrePendiente;
    porId('texto-reintento').textContent = `Volveremos a intentar en ${espera} s.`;
  }

  mostrarTextoSinEmpresa(texto) {
    porId('texto-sin-empresa').textContent = texto;
  }

  // ---------- Ingreso y PIN ----------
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

  // ---------- Credencial ----------
  mostrarPerfil({ iniciales, nombre, cargo, codigo }) {
    porId('iniciales').textContent = iniciales;
    porId('nombre').textContent = nombre;
    porId('cargo').textContent = cargo ?? '';
    porId('codigo-empleado').textContent = `Cód. ${codigo}`;
  }

  mostrarAvisoOtraEmpresa(texto) {
    porId('aviso-otra-empresa').hidden = !texto;
    if (texto) {
      porId('texto-otra-empresa').textContent = texto;
    }
  }

  mostrarEstadoRed(estadoRed) {
    const fuera = estadoRed === 'FUERA_DE_RED';
    porId('bloque-fuera').hidden = !fuera;
    porId('indicacion').textContent = fuera
      ? 'Si ya cambiaste al Wi-Fi, vuelve a esta pantalla y se actualiza sola.'
      : 'Muestra este código a la tablet de la entrada.';
    const [clase, texto] = ESTADOS_RED[estadoRed];
    porId('estado-red').className = `aviso ${clase}`;
    porId('estado-red').textContent = texto;
  }

  mostrarQr(texto) {
    dibujarQr(porId('qr'), porId('qr-modulos'), texto);
    porId('bloque-qr').hidden = false;
  }

  ocultarQr() {
    borrarQr(porId('qr-modulos'));
    porId('bloque-qr').hidden = true;
  }

  /** Texto y barra de tiempo hasta el próximo QR. */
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
