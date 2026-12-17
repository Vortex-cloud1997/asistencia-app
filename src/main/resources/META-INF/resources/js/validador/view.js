import QrScanner from '../../vendor/qr-scanner.min.js';
import { aviso, crear, porId } from '../shared/dom.js';
import { fechaLarga, hora, horaConSegundos, relojEn } from '../shared/tiempo.js';

const MAXIMO_RECIENTES = 5;

/** Vista del quiosco: DOM, cámara y pantalla. No decide nada ni llama a la API. */
export class ValidadorView {
  escaner = null;

  // ---------- Eventos ----------
  alGuardarConfig(manejador) {
    porId('form-config').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador(porId('llave').value.trim(), porId('tipo-camara').value);
    });
  }

  alReconfigurar(manejador) {
    porId('reconfigurar').addEventListener('click', () => manejador());
  }

  alVolverVisible(manejador) {
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') manejador();
    });
  }

  // ---------- Vistas ----------
  mostrarConfig(mensaje, camara) {
    porId('vista-quiosco').hidden = true;
    porId('vista-config').hidden = false;
    porId('tipo-camara').value = camara;
    aviso(porId('error-config'), mensaje);
  }

  limpiarLlave() {
    porId('llave').value = '';
  }

  mostrarQuiosco() {
    porId('vista-config').hidden = true;
    porId('vista-quiosco').hidden = false;
  }

  iniciarReloj() {
    porId('fecha').textContent = fechaLarga();
    relojEn(porId('reloj'));
  }

  pintarIdentidad(empresa, sede) {
    const partes = [empresa, sede].filter(Boolean);
    if (partes.length) {
      porId('empresa-equipo').textContent = partes.join(' · ');
    }
  }

  // ---------- Estado del equipo ----------
  pintarRed(ok, texto) {
    porId('punto-red').className = `punto ${ok ? 'punto--ok' : 'punto--mal'}`;
    porId('texto-red').textContent = texto;
  }

  pintarLatido(segundos) {
    porId('texto-latido').textContent = `Último latido: hace ${segundos} s`;
  }

  // ---------- Resultado de la marcación ----------
  mostrarExito({ nombre, iniciales, cargo, tipo, fechaHora }) {
    const resultado = porId('resultado');
    resultado.className = 'resultado resultado--exito';
    resultado.replaceChildren(
      crear('span', 'resultado__titulo', tipo === 'ENTRADA' ? 'Entrada registrada' : 'Salida registrada'),
      persona(nombre, iniciales, cargo),
      crear('span', 'resultado__hora', horaConSegundos(fechaHora)),
    );
  }

  mostrarError(mensaje) {
    const resultado = porId('resultado');
    resultado.className = 'resultado resultado--error';
    resultado.replaceChildren(
      crear('span', 'resultado__titulo', 'No se pudo marcar'),
      crear('span', 'resultado__mensaje', mensaje),
    );
  }

  mostrarVencido(mensaje) {
    const resultado = porId('resultado');
    resultado.className = 'resultado resultado--vencido';
    resultado.replaceChildren(
      crear('span', 'resultado__titulo', 'Código vencido'),
      crear('span', 'resultado__mensaje', mensaje),
    );
  }

  mostrarEspera() {
    const resultado = porId('resultado');
    resultado.className = 'resultado';
    resultado.replaceChildren(
      crear('span', 'resultado__titulo', 'Lista para marcar'),
      crear('span', 'resultado__mensaje', 'La marcación se registra sola y toma una foto como respaldo.'),
    );
  }

  agregarReciente({ nombre, tipo, fechaHora }) {
    const fila = document.createElement('li');
    fila.append(crear('span', null, nombre),
      crear('span', null, `${tipo === 'ENTRADA' ? 'Entrada' : 'Salida'} · ${hora(fechaHora)}`));
    const lista = porId('recientes');
    lista.prepend(fila);
    while (lista.children.length > MAXIMO_RECIENTES) {
      lista.lastElementChild.remove();
    }
  }

  // ---------- Cámara y pantalla ----------
  /** Lanza un error si no se puede abrir la cámara. */
  async encenderCamara(camara, alLeer) {
    porId('camara').classList.toggle('camara--trasera', camara === 'environment');
    this.escaner = new QrScanner(porId('video'), (resultado) => alLeer(resultado.data), {
      preferredCamera: camara,
      maxScansPerSecond: 5,
      returnDetailedScanResult: true,
    });
    await this.escaner.start();
  }

  detenerCamara() {
    this.escaner?.stop();
  }

  mostrarErrorCamara(mensaje) {
    aviso(porId('error-camara'), mensaje);
  }

  /** Foto pequeña (~30 KB) como respaldo, en base64 sin el prefijo «data:». */
  tomarFoto() {
    const video = porId('video');
    if (!video.videoWidth) {
      return null;
    }
    const lienzo = document.createElement('canvas');
    lienzo.width = 320;
    lienzo.height = Math.round(320 * video.videoHeight / video.videoWidth);
    lienzo.getContext('2d').drawImage(video, 0, 0, lienzo.width, lienzo.height);
    return lienzo.toDataURL('image/jpeg', 0.6).split(',')[1];
  }

  /** Evita que se apague la pantalla, donde se soporte. */
  async mantenerPantallaEncendida() {
    try {
      await navigator.wakeLock?.request('screen');
    } catch {
      // sin permiso o sin soporte: se ignora
    }
  }
}

function persona(nombre, iniciales, cargo) {
  const caja = crear('div', 'resultado__persona');
  const datos = document.createElement('div');
  datos.append(crear('div', 'resultado__nombre', nombre),
    crear('div', 'resultado__detalle', `${cargo ?? ''} · foto guardada`));
  caja.append(crear('div', 'avatar', iniciales), datos);
  return caja;
}
