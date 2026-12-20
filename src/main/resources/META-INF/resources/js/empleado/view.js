import QrScanner from '../../vendor/qr-scanner.min.js';
import { aviso, crear, porId } from '../shared/dom.js';
import { aplicarIdentidad as pintarIdentidad } from '../shared/identidad.js';
import { borrarQr, dibujarQr } from '../shared/qr.js';
import { fechaCorta, fechaLarga, hora, relojEn } from '../shared/tiempo.js';

const VISTAS = ['cargando', 'sin-conexion', 'sin-empresa', 'login', 'pin', 'qr', 'mis-marcaciones', 'aviso'];
/** «marcar» (modo escritorio) usa la misma pantalla que «qr», sin el código y con el botón «Marcar». */
const SECCION = { marcar: 'qr' };
const PASOS_MARCAR = {
  listo: 'Toca «Marcar» y escanea el código que muestra tu PC.',
  escaneando: 'Apunta la cámara al código de tu PC.',
  foto: 'Mira a la cámara: tomamos una foto como respaldo.',
  enviando: 'Registrando tu marcación…',
};
const PASO_DESDE_CASA = 'Hoy tienes teletrabajo: toca «Marcar desde casa». Se toma una foto y tu ubicación.';
const PASO_TELETRABAJO = 'Hoy tienes teletrabajo: toca «Marcar» y escanea el código de tu PC desde donde estés.';
const ESPERA_SELFIE_MS = 5_000;
const ESPERA_IMAGEN_MS = 2_000;   // hasta que la cámara frontal entrega su primera imagen
const AJUSTE_CAMARA_MS = 500;     // y un poco más para que ajuste la luz
const ESTADOS_RED = {
  EN_RED: ['aviso--exito', 'Conectado a la red de la empresa'],
  SIN_REFERENCIA: ['aviso--neutro', 'Muestra tu código a la tablet para marcar'],
  FUERA_DE_RED: ['aviso--naranja', 'Conectado a una red externa (datos móviles u otro Wi-Fi)'],
};

/** Vista de la credencial: DOM y eventos del navegador. No decide nada ni llama a la API. */
export class EmpleadoView {
  escaner = null;            // QrScanner mientras se escanea el código de la PC
  terminarEscaneo = null;    // resuelve la promesa de escanear()
  flujoSelfie = null;        // MediaStream de la cámara frontal

  // ---------- Eventos ----------
  alIngresar(manejador) {
    enviarFormulario('form-login', () => manejador(porId('codigo').value.trim(), porId('pin').value));
  }

  alRecuperarEnlace(manejador) {
    enviarFormulario('form-enlace-empresa', () => manejador(porId('enlace-empresa').value, location.href));
  }

  abrirEnlace(enlace) {
    location.replace(enlace);
  }

  mostrarErrorEnlace(mensaje) {
    aviso(porId('error-enlace-empresa'), mensaje);
  }

  alDefinirPin(manejador) {
    enviarFormulario('form-pin', () => manejador(porId('pin-nuevo').value, porId('pin-confirmacion').value));
  }

  alSalir(manejador) {
    for (const id of ['salir', 'salir-pin', 'salir-aviso', 'cambiar-empresa']) {
      porId(id).addEventListener('click', () => manejador());
    }
  }

  alVerMisMarcaciones(manejador) {
    porId('ver-mis-marcaciones').addEventListener('click', () => manejador());
  }

  alVolverACredencial(manejador) {
    for (const id of ['volver-credencial', 'volver-de-aviso']) {
      porId(id).addEventListener('click', () => manejador());
    }
  }

  alVerAviso(manejador) {
    porId('ver-privacidad').addEventListener('click', () => manejador());
  }

  alAceptarAviso(manejador) {
    porId('aceptar-aviso').addEventListener('click', () => manejador());
  }

  /** paso: -1 (mes anterior) o 1 (siguiente). */
  alCambiarMes(manejador) {
    porId('mes-anterior').addEventListener('click', () => manejador(-1));
    porId('mes-siguiente').addEventListener('click', () => manejador(1));
  }

  alReintentarQr(manejador) {
    porId('reintentar').addEventListener('click', () => manejador());
  }

  alMarcar(manejador) {
    porId('marcar').addEventListener('click', () => manejador());
    porId('cancelar-escaneo').addEventListener('click', () => this.cancelarEscaneo());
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
    const seccion = SECCION[vista] ?? vista;
    for (const v of VISTAS) {
      porId(`vista-${v}`).hidden = v !== seccion;
    }
    const escritorio = vista === 'marcar';
    porId('bloque-marcar').hidden = !escritorio;
    for (const id of ['progreso-qr', 'estado-red']) {
      porId(id).hidden = escritorio;
    }
    if (escritorio) {
      porId('bloque-fuera').hidden = true;
      porId('indicacion').textContent = 'Marca con el código que muestra tu PC.';
    }
  }

  iniciarReloj() {
    porId('fecha').textContent = fechaLarga();
    relojEn(porId('reloj'));
  }

  mostrarVersion(texto) {
    porId('version').textContent = texto;
  }

  /** Logo, nombre y color de la empresa; sin empresa, la marca MarcaQR. */
  aplicarIdentidad(empresa) {
    pintarIdentidad(empresa);
  }

  limpiarDatosPersonales() {
    for (const id of ['iniciales', 'nombre', 'cargo', 'codigo-empleado']) {
      porId(id).textContent = '';
    }
    this.mostrarHoy(null);
    for (const id of ['mes-totales', 'mes-dias']) {
      porId(id).replaceChildren();
    }
    porId('mes-nombre').textContent = '';
    this.ocultarQr();
    this.cancelarEscaneo();
    this.prepararMarcar();
  }

  // ---------- Hoy y mis marcaciones ----------
  /** linea: { marcas, avisos } (lineaDeHoy) o null para ocultarla. */
  mostrarHoy(linea) {
    porId('mi-hoy').hidden = !linea || (!linea.marcas && !linea.avisos.length);
    porId('mi-hoy-marcas').textContent = linea?.marcas ? `Hoy: ${linea.marcas}` : '';
    porId('mi-hoy-marcas').hidden = !linea?.marcas;
    porId('mi-hoy-avisos').replaceChildren(...(linea?.avisos ?? []).map((texto) => crear('p', 'aviso aviso--naranja', texto)));
  }

  /** mes: { nombre, totales: [[nombre, valor]], dias (diasDelMes), anterior, siguiente } */
  mostrarMes({ nombre, totales, dias, anterior, siguiente }) {
    porId('mes-nombre').textContent = nombre;
    porId('mes-anterior').disabled = !anterior;
    porId('mes-siguiente').disabled = !siguiente;
    porId('mes-totales').replaceChildren(...totales.map(([etiqueta, valor]) => {
      const caja = crear('div');
      caja.append(crear('dt', null, etiqueta), crear('dd', null, valor ?? '—'));
      return caja;
    }));
    porId('mes-dias').replaceChildren(...dias.map((d) => {
      const li = crear('li');
      const detalles = crear('details');
      const resumen = crear('summary');
      const [tono, texto] = d.estado;
      resumen.append(crear('span', 'dia-mes__titulo', d.titulo), crear('span', `chip chip--${tono}`, texto),
        crear('span', 'dia-mes__resumen', d.resumen));
      const marcas = crear('ul', 'dia-mes__marcas');
      marcas.append(...(d.marcas.length ? d.marcas : [null]).map((m) => {
        if (!m) return crear('li', 'dia-mes__detalle', 'Sin marcas este día.');
        const item = crear('li', `dia-mes__marca${m.anulada ? ' dia-mes__marca--anulada' : ''}`);
        item.append(crear('span', 'dia-mes__hora', m.texto), crear('span', 'dia-mes__detalle', m.detalle));
        if (m.nota) item.append(crear('span', 'dia-mes__nota', m.nota));
        return item;
      }));
      detalles.append(resumen, marcas);
      li.append(detalles);
      return li;
    }));
    porId('mes-vacio').hidden = dias.length > 0;
  }

  mostrarErrorMes(mensaje) {
    aviso(porId('error-mes'), mensaje);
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

  // ---------- Aviso de privacidad ----------
  /**
   * pendiente: debe tocar «Entendido» antes de marcar (sin «Volver»). Si ya lo aceptó, solo lo relee.
   * El texto lo escribe la empresa: textContent, nunca innerHTML.
   */
  mostrarAviso({ texto, pendiente, aceptadoEn }) {
    porId('aviso-texto').textContent = texto ?? '';
    porId('aviso-pendiente').hidden = !pendiente;
    porId('aceptar-aviso').hidden = !pendiente;
    porId('aceptar-aviso').disabled = false;
    porId('salir-aviso').hidden = !pendiente;
    porId('volver-de-aviso').hidden = pendiente;
    porId('aviso-aceptado').hidden = pendiente || !aceptadoEn;
    porId('aviso-aceptado').textContent = aceptadoEn ? `Lo aceptaste el ${fechaCorta(aceptadoEn)}.` : '';
    aviso(porId('error-aviso'), null);
  }

  /** Mientras se envía el «Entendido»: un solo toque. */
  enviandoAviso(enviando) {
    porId('aceptar-aviso').disabled = enviando;
  }

  mostrarErrorAviso(mensaje) {
    aviso(porId('error-aviso'), mensaje);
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

  // ---------- Marcar (modo escritorio) ----------
  /** desdeCasa: sin QR (teletrabajo de quien marca con tablet). teletrabajo: hoy no se le exige estar en una sede. */
  prepararMarcar({ desdeCasa = false, teletrabajo = false } = {}) {
    this.desdeCasa = desdeCasa;
    this.teletrabajo = teletrabajo;
    porId('marcar').textContent = desdeCasa ? 'Marcar desde casa' : 'Marcar';
    this.mostrarPasoMarcar('listo');
  }

  /** listo · escaneando · foto · enviando */
  mostrarPasoMarcar(paso) {
    porId('paso-marcar').textContent = paso === 'listo' && this.desdeCasa ? PASO_DESDE_CASA
      : paso === 'listo' && this.teletrabajo ? PASO_TELETRABAJO
        : PASOS_MARCAR[paso];
    porId('escaner').hidden = paso !== 'escaneando' && paso !== 'foto';
    porId('escaner').classList.toggle('escaner--selfie', paso === 'foto');
    porId('marcar').hidden = paso !== 'listo';
    porId('cancelar-escaneo').hidden = paso !== 'escaneando';
    if (paso !== 'listo') {
      porId('resultado-marcar').hidden = true;
      aviso(porId('aviso-marcar'), null);
      aviso(porId('error-marcar'), null);
    }
  }

  /** ENTRADA o SALIDA en grande, con la hora y, si fue fuera de zona, el aviso. */
  mostrarMarcado({ tipo, fechaHora }, avisoZona) {
    this.mostrarPasoMarcar('listo');
    porId('paso-marcar').textContent = '';
    porId('marcado-tipo').textContent = tipo === 'ENTRADA' ? 'Entrada registrada' : 'Salida registrada';
    porId('marcado-hora').textContent = hora(fechaHora);
    porId('resultado-marcar').hidden = false;
    aviso(porId('aviso-marcar'), avisoZona);
  }

  mostrarErrorMarcar(mensaje) {
    this.mostrarPasoMarcar('listo');
    porId('resultado-marcar').hidden = true;
    aviso(porId('aviso-marcar'), null);
    aviso(porId('error-marcar'), mensaje);
  }

  /**
   * Abre la cámara trasera hasta leer un código válido.
   * @returns el texto del código, o null si se canceló. Falla si no se puede abrir la cámara.
   */
  async escanear(esValido) {
    this.cancelarEscaneo();
    const leido = new Promise((resolver) => { this.terminarEscaneo = resolver; });
    this.escaner = new QrScanner(porId('video-marcar'), ({ data }) => {
      if (esValido(data)) this.cancelarEscaneo(data);
    }, { preferredCamera: 'environment', maxScansPerSecond: 5, returnDetailedScanResult: true });
    try {
      await this.escaner.start();
    } catch (error) {
      this.cancelarEscaneo();
      throw error;
    }
    return leido;
  }

  /** Apaga las cámaras. Si se estaba escaneando, escanear() responde {@code valor} (null = cancelado). */
  cancelarEscaneo(valor = null) {
    // pause(true) suelta la cámara trasera ya (stop() lo haría 300 ms después): en el iPhone solo puede
    // haber una cámara encendida, y la frontal se pide enseguida para la foto
    this.escaner?.pause(true);
    this.escaner?.destroy();
    this.escaner = null;
    this.flujoSelfie?.getTracks().forEach((pista) => pista.stop());
    this.flujoSelfie = null;
    const terminar = this.terminarEscaneo;
    this.terminarEscaneo = null;
    terminar?.(valor);
  }

  /** Foto pequeña (~30 KB) con la cámara frontal, en base64 sin «data:». Null si no se pudo: no impide marcar. */
  async tomarSelfie() {
    const video = porId('video-selfie');
    try {
      this.flujoSelfie = await camaraFrontal();
      video.srcObject = this.flujoSelfie;
      await video.play();
      if (!(await primeraImagen(video, ESPERA_IMAGEN_MS))) return null;
      await new Promise((listo) => { setTimeout(listo, AJUSTE_CAMARA_MS); });
      const lienzo = document.createElement('canvas');
      lienzo.width = 320;
      lienzo.height = Math.round(320 * video.videoHeight / video.videoWidth);
      lienzo.getContext('2d').drawImage(video, 0, 0, lienzo.width, lienzo.height);
      return lienzo.toDataURL('image/jpeg', 0.6).split(',')[1];
    } catch (error) {
      console.warn('MarcaQR: se marca sin foto', error);   // se ve en el inspector del navegador
      return null;
    } finally {
      this.flujoSelfie?.getTracks().forEach((pista) => pista.stop());
      this.flujoSelfie = null;
      video.srcObject = null;
    }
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

/** Rechaza si la promesa no termina a tiempo (p. ej. el permiso de la cámara quedó sin responder). */
function conEspera(promesa, ms) {
  return Promise.race([promesa, new Promise((_, rechazar) => { setTimeout(() => rechazar(new Error('tiempo')), ms); })]);
}

/** La cámara frontal. Si el teléfono todavía está soltando la trasera, reintenta una vez. */
async function camaraFrontal() {
  const pedir = () => conEspera(navigator.mediaDevices.getUserMedia(
    { video: { facingMode: 'user', width: { ideal: 640 } }, audio: false }), ESPERA_SELFIE_MS);
  try {
    return await pedir();
  } catch (error) {
    if (error?.name === 'NotAllowedError') throw error;   // sin permiso: reintentar no sirve
    await new Promise((listo) => { setTimeout(listo, 400); });
    return pedir();
  }
}

/** Espera a que el video tenga imagen (en Safari, play() puede terminar antes). false si no llega a tiempo. */
function primeraImagen(video, esperaMs) {
  const limite = performance.now() + esperaMs;
  return new Promise((responder) => {
    const revisar = () => {
      if (video.videoWidth > 0 && video.readyState >= 2) responder(true);
      else if (performance.now() > limite) responder(false);
      else requestAnimationFrame(revisar);
    };
    revisar();
  });
}
