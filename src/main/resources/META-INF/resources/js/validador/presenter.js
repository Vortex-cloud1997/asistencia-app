import { esTokenDeAsistencia } from './model.js';

const CADA_LATIDO_MS = 60_000;
const PAUSA_TRAS_MARCAR_MS = 3500;   // tiempo para leer el resultado
const MISMA_LECTURA_MS = 5000;       // el celular puede seguir frente a la cámara
const ERROR_CAMARA = 'No se pudo abrir la cámara. Revisa el permiso del navegador '
  + 'y que la página se abra por HTTPS (o localhost).';

/** Tiempo real; las pruebas pasan uno falso. */
const RELOJ = { ahora: () => Date.now(), cada: (f, ms) => setInterval(f, ms), despues: (f, ms) => setTimeout(f, ms) };

export class ValidadorPresenter {
  ocupado = false;
  ultimoLeido = { texto: null, en: 0 };
  ultimoLatido = null;
  iniciado = false;

  constructor(vista, modelo, reloj = RELOJ) {
    this.vista = vista;
    this.modelo = modelo;
    this.reloj = reloj;
  }

  iniciar() {
    this.vista.alGuardarConfig((llave, camara) => this.guardarConfig(llave, camara));
    this.vista.alReconfigurar(() => this.mostrarConfig());
    if (this.modelo.llave) {
      this.iniciarQuiosco();
    } else {
      this.mostrarConfig();
    }
  }

  // ---------- Configuración ----------
  mostrarConfig(mensaje) {
    this.vista.detenerCamara();
    this.vista.mostrarConfig(mensaje, this.modelo.camara);
  }

  async guardarConfig(llave, camara) {
    this.modelo.configurar(llave, camara);
    try {
      await this.latir();   // probar la llave antes de empezar
      this.vista.limpiarLlave();
      this.iniciarQuiosco();
    } catch (error) {
      this.mostrarConfig(error.estado === 401 ? 'La llave no es válida.' : error.mensaje);
    }
  }

  // ---------- Quiosco ----------
  iniciarQuiosco() {
    this.vista.mostrarQuiosco();
    this.encenderCamara();
    this.cargarIdentidad();   // también al reconfigurar: la llave nueva puede ser de otra sede
    if (this.iniciado) {
      return;
    }
    this.iniciado = true;
    this.vista.iniciarReloj();
    this.latirSinFallar();
    this.reloj.cada(() => this.latirSinFallar(), CADA_LATIDO_MS);
    this.reloj.cada(() => this.pintarLatido(), 1000);
    this.vista.mantenerPantallaEncendida();
    this.vista.alVolverVisible(() => this.vista.mantenerPantallaEncendida());   // el bloqueo se suelta al ocultar
  }

  async encenderCamara() {
    try {
      await this.vista.encenderCamara(this.modelo.camara, (texto) => this.procesar(texto));
      this.vista.mostrarErrorCamara(null);
    } catch {
      this.vista.mostrarErrorCamara(ERROR_CAMARA);
    }
  }

  /** Si falla, el encabezado se queda con el texto genérico: no impide marcar. */
  async cargarIdentidad() {
    try {
      const { empresa, sede } = await this.modelo.identidad();
      this.vista.pintarIdentidad(empresa, sede);
    } catch {
      // sin nombre no pasa nada; el latido ya avisa si la llave dejó de servir
    }
  }

  // ---------- Latido ----------
  async latir() {
    await this.modelo.latir();
    this.ultimoLatido = this.reloj.ahora();
    this.vista.pintarRed(true, 'Red de la empresa: conectada');
  }

  async latirSinFallar() {
    try {
      await this.latir();
    } catch (error) {
      if (error.estado === 401) {
        this.mostrarConfig('La llave de este equipo ya no es válida.');
        return;
      }
      this.vista.pintarRed(false, error.mensaje);
    }
  }

  pintarLatido() {
    if (this.ultimoLatido) {
      this.vista.pintarLatido(Math.round((this.reloj.ahora() - this.ultimoLatido) / 1000));
    }
  }

  // ---------- Lectura de un QR ----------
  async procesar(texto) {
    const ahora = this.reloj.ahora();
    if (this.ocupado || (texto === this.ultimoLeido.texto && ahora - this.ultimoLeido.en < MISMA_LECTURA_MS)) {
      return;
    }
    this.ultimoLeido = { texto, en: ahora };

    if (!esTokenDeAsistencia(texto)) {
      this.vista.mostrarError('Este QR no es de asistencia.');
      return;
    }

    this.ocupado = true;
    try {
      const marcacion = await this.modelo.validar(texto, this.vista.tomarFoto());
      this.ultimoLatido = this.reloj.ahora();   // la validación también cuenta como latido
      this.vista.mostrarExito(marcacion);
      this.vista.agregarReciente(marcacion);
    } catch (error) {
      if (error.motivo === 'TOKEN_VENCIDO') {
        this.vista.mostrarVencido(error.mensaje);   // no es una falla: basta con mostrar el código nuevo
      } else {
        this.vista.mostrarError(error.mensaje);
      }
    }
    this.reloj.despues(() => {
      this.ocupado = false;
      this.vista.mostrarEspera();
    }, PAUSA_TRAS_MARCAR_MS);
  }
}
