import { esTokenDeAsistencia } from '../shared/qr.js';
import { PROBLEMAS_UBICACION, seguirUbicacion } from '../shared/ubicacion.js';
import { diasDelMes, lineaDeHoy, mesesDisponibles, nombreDelMes, totalesDelMes } from './asistencia.js';
import { enlaceDeEmpresa, problemaDePin } from './model.js';

const MARGEN_OCULTAR_S = 4;           // la vigencia supera a la renovación en ≥ 5 s (lo exige el servidor)
const ESPERAS_REINTENTO_S = [5, 10, 20, 30];
const SIN_CONEXION = 'No pudimos conectar con el servidor. Intenta nuevamente.';
const ENLACE_NO_VALIDO = 'El enlace de tu empresa no es válido. Pide uno nuevo.';
const SIN_CAMARA = 'No se pudo abrir la cámara. Revisa que el navegador tenga permiso para usarla.';
const MOSTRAR_RESULTADO_S = 10;   // después vuelve al botón «Marcar»

/** Tiempo real; las pruebas pasan uno falso. */
const RELOJ = { despues: (f, ms) => setTimeout(f, ms), cancelar: (id) => clearTimeout(id) };
/** GPS real; las pruebas pasan uno falso. */
const SENSORES = { ubicacion: () => seguirUbicacion() };

/**
 * Máquina de estados de la credencial: cargando → login / pin / aviso / qr / marcar / mis-marcaciones /
 * sin-conexion / sin-empresa.
 * «aviso» es el de privacidad: antes de la primera marca (y de cada versión nueva) debe tocar «Entendido».
 * «qr» es el modo tablet (el celular muestra su código); «marcar», el modo escritorio (el celular escanea
 * el código de la PC del empleado y envía su ubicación y una foto).
 * Cada cambio de pantalla abre un «ciclo» nuevo: las respuestas que llegan de un ciclo anterior se descartan.
 */
export class EmpleadoPresenter {
  vistaActual = 'cargando';
  ciclo = 0;
  temporizador = null;   // próxima renovación o reintento
  ocultador = null;      // oculta el QR si no llega uno nuevo a tiempo
  reintentos = 0;
  reintentar = () => this.iniciarSesion();
  marcando = false;      // modo escritorio: hay una marcación en curso (cámara, foto o envío)
  meses = [];            // mis marcaciones: los que puede ver, del actual hacia atrás
  mesVisto = 0;          // índice en meses
  versionAviso = null;   // la versión del aviso que está leyendo (se envía al tocar «Entendido»)
  aceptandoAviso = false;

  /** @param pwa { iniciar({ esMomentoSeguro, antesDeActualizar }), revisar() } */
  constructor(vista, modelo, pwa, reloj = RELOJ, sensores = SENSORES) {
    this.vista = vista;
    this.modelo = modelo;
    this.pwa = pwa;
    this.reloj = reloj;
    this.sensores = sensores;
  }

  iniciar() {
    const v = this.vista;
    v.alIngresar((codigo, pin) => this.ingresar(codigo, pin));
    v.alRecuperarEnlace((enlace, pagina) => {
      const destino = enlaceDeEmpresa(enlace, pagina);
      if (destino) v.abrirEnlace(destino);
      else v.mostrarErrorEnlace('Pega el enlace completo de tu empresa para esta aplicación.');
    });
    v.alDefinirPin((pin, confirmacion) => this.definirPin(pin, confirmacion));
    v.alSalir(() => this.salir());   // también «cambiar de empresa»: al salir se presenta la del enlace
    v.alReintentarQr(() => this.refrescar());
    v.alMarcar(() => this.marcar());
    v.alVerMisMarcaciones(() => this.abrirMisMarcaciones());
    v.alVerAviso(() => this.abrirAviso());
    v.alAceptarAviso(() => this.aceptarAviso());
    v.alVolverACredencial(() => this.iniciarSesion());   // vuelve a pedir el perfil: la credencial siempre al día
    v.alCambiarMes((paso) => this.cambiarMes(paso));
    v.alReintentarConexion(() => this.reintentarAhora());
    v.alCambiarVisibilidad((oculta) => this.cambioDeVisibilidad(oculta));
    v.alConectar(() => {
      if (this.vistaActual === 'sin-conexion') this.reintentarAhora();
    });
    v.alDesconectar(() => {
      if (this.vistaActual === 'qr') this.sinConexion(() => this.iniciarSesion());
    });
    v.alCambiarRed(() => {   // solo Chrome
      if (this.vistaActual === 'qr') this.refrescar();
    });
    v.iniciarReloj();

    this.pwa.iniciar({
      esMomentoSeguro: () => this.esMomentoSeguro(),
      antesDeActualizar: () => this.vaciarPantalla(),
    });
    this.modelo.olvidarPerfilAntiguo();
    this.mostrarVersiones();
    return this.iniciarSesion();
  }

  /** Versión del servidor y la del código de este teléfono; si quedó vieja, pide buscar la nueva. */
  async mostrarVersiones() {
    try {
      const [servidor, local] = await Promise.all([this.modelo.version(), this.pwa.versionLocal?.() ?? null]);
      const desactualizada = Boolean(local && servidor.app && local !== servidor.app);
      this.vista.mostrarVersion(textoDeVersion(servidor, local, desactualizada));
      if (desactualizada) this.pwa.buscarActualizacion?.();
    } catch {
      // sin conexión: el pie queda vacío
    }
  }

  // ---------- Utilidades del ciclo ----------
  mostrar(vista) {
    this.vistaActual = vista;
    this.vista.mostrar(vista);
    this.pwa.revisar();
  }

  nuevoCiclo() {
    this.ciclo++;
    this.reloj.cancelar(this.temporizador);
    this.reloj.cancelar(this.ocultador);
    return this.ciclo;
  }

  /** Sin datos personales ni QR en pantalla. */
  vaciarPantalla() {
    this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    this.mostrar('cargando');
  }

  /** Se actualiza solo cuando no hay un QR en pantalla ni un PIN a medio escribir. */
  esMomentoSeguro() {
    return this.vistaActual !== 'qr'
      && !this.marcando
      && !(this.vistaActual === 'login' && this.vista.hayPinEscrito())
      && !(this.vistaActual === 'pin' && this.vista.hayPinNuevoEscrito());
  }

  reintentarAhora() {
    this.reintentos = 0;
    this.reintentar();
  }

  // ---------- Inicio, regreso y conexión ----------
  /** Valida con el servidor antes de mostrar datos personales o un QR. */
  async iniciarSesion() {
    const mio = this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    this.mostrar('cargando');
    try {
      if (this.modelo.cierrePendiente) {
        await this.modelo.salir();   // completa un cierre hecho sin conexión
        this.modelo.cierrePendiente = false;
        if (mio === this.ciclo) await this.prepararLogin();
        return;
      }
      const perfil = await this.modelo.perfil();
      // En segundo plano (p. ej. recargada por una actualización) no se muestra la credencial:
      // se queda en «cargando» y el regreso a la app la reinicia
      if (mio === this.ciclo && !this.vista.estaOculta()) this.entrar(perfil);
    } catch (error) {
      if (mio !== this.ciclo) return;
      if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
        await this.prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
      } else {
        this.sinConexion(() => this.iniciarSesion());
      }
    }
  }

  sinConexion(accion) {
    this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    this.reintentar = accion;
    const espera = ESPERAS_REINTENTO_S[Math.min(this.reintentos, ESPERAS_REINTENTO_S.length - 1)];
    this.reintentos++;
    this.vista.prepararSinConexion({ cierrePendiente: this.modelo.cierrePendiente, espera });
    this.mostrar('sin-conexion');
    this.temporizador = this.reloj.despues(() => this.reintentar(), espera * 1000);
  }

  cambioDeVisibilidad(oculta) {
    if (oculta) {
      // En segundo plano no se piden tokens ni queda un QR (ni la cámara, ni su asistencia) en pantalla
      if (['qr', 'marcar', 'mis-marcaciones'].includes(this.vistaActual)) this.vaciarPantalla();
    } else if (this.vistaActual === 'cargando' || this.vistaActual === 'sin-conexion') {
      this.reintentos = 0;
      this.iniciarSesion();
    }
  }

  // ---------- Ingreso ----------
  /** Presenta el ingreso de la empresa del enlace o de la última usada; nunca elige otra. */
  async prepararLogin(mensaje = null) {
    const mio = this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    const codigo = this.modelo.empresaDelEnlace ?? this.modelo.empresaGuardada;
    if (!codigo) {
      this.vista.aplicarIdentidad(null);
      this.mostrar('sin-empresa');
      return;
    }
    try {
      const empresa = await this.modelo.empresa(codigo);
      if (mio !== this.ciclo) return;
      this.vista.aplicarIdentidad(empresa);
      this.modelo.empresaGuardada = empresa.code;
      this.reintentos = 0;
      this.vista.mostrarErrorLogin(mensaje);
      this.mostrar('login');
    } catch (error) {
      if (mio !== this.ciclo) return;
      if (error.estado === 404) {
        if (codigo === this.modelo.empresaGuardada) this.modelo.empresaGuardada = null;
        this.vista.aplicarIdentidad(null);
        this.vista.mostrarTextoSinEmpresa(ENLACE_NO_VALIDO);
        this.mostrar('sin-empresa');
      } else {
        this.sinConexion(() => this.prepararLogin(mensaje));
      }
    }
  }

  async ingresar(codigo, pin) {
    this.vista.mostrarErrorLogin(null);
    try {
      const perfil = await this.modelo.ingresar(codigo, pin);
      this.modelo.cierrePendiente = false;   // el nuevo ingreso ya reemplazó a la sesión anterior
      this.vista.limpiarPin();
      this.entrar(perfil);
    } catch (error) {
      this.vista.mostrarErrorLogin(error.estado === 0 ? SIN_CONEXION : error.mensaje);
    }
  }

  entrar(perfil) {
    this.nuevoCiclo();
    this.vista.aplicarIdentidad(perfil.empresa);
    this.modelo.empresaGuardada = perfil.empresa.code;
    this.vista.mostrarPerfil(perfil);

    // Un enlace de otra empresa no mezcla identidades: se mantiene la sesión abierta
    const enlace = this.modelo.empresaDelEnlace;
    const otra = Boolean(enlace) && enlace !== perfil.empresa.code;
    this.vista.mostrarAvisoOtraEmpresa(otra
      ? `Tienes una sesión abierta en ${perfil.empresa.name}. Para ingresar a otra empresa, primero sal.`
      : null);

    this.reintentos = 0;
    if (perfil.cambiarPin) {   // PIN temporal: el servidor no entrega QR hasta que defina el suyo
      this.vista.mostrarErrorPin(null);
      this.mostrar('pin');
      return;
    }
    if (perfil.avisoPendiente) {   // el servidor no deja marcar hasta que acepte la versión vigente
      this.abrirAviso();
      return;
    }
    // Cada empleado marca de una forma; un servidor anterior solo decía la de la empresa.
    // Quien marca con tablet, en un día de teletrabajo, marca desde la app (sin QR: foto y ubicación)
    const desdeSuPc = (perfil.modo ?? perfil.empresa.punchMode) === 'DESK';
    this.desdeCasa = !desdeSuPc && Boolean(perfil.teletrabajoHoy);
    if (desdeSuPc || this.desdeCasa) {
      this.vista.prepararMarcar({ desdeCasa: this.desdeCasa, teletrabajo: Boolean(perfil.teletrabajoHoy) });
      this.mostrar('marcar');
      this.cargarHoy();
      return;
    }
    this.mostrar('qr');
    this.refrescar();
    this.cargarHoy();
  }

  // ---------- Aviso de privacidad ----------
  /** Lo lee antes de marcar (si está pendiente) o cuando quiera desde «Privacidad». */
  async abrirAviso() {
    const mio = this.nuevoCiclo();
    this.mostrar('cargando');
    try {
      const aviso = await this.modelo.aviso();
      if (mio !== this.ciclo) return;
      this.versionAviso = aviso.version;
      this.vista.mostrarAviso({ texto: aviso.text, pendiente: !aviso.accepted, aceptadoEn: aviso.acceptedAt });
      this.mostrar('aviso');
    } catch (error) {
      if (mio !== this.ciclo) return;
      if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
        await this.prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
      } else {
        this.sinConexion(() => this.iniciarSesion());
      }
    }
  }

  async aceptarAviso() {
    if (this.aceptandoAviso) return;
    this.aceptandoAviso = true;
    this.vista.enviandoAviso(true);
    try {
      await this.modelo.aceptarAviso(this.versionAviso);
      this.iniciarSesion();   // vuelve a pedir el perfil: ya sin aviso pendiente, muestra el QR o «Marcar»
    } catch (error) {
      if (error.motivo === 'AVISO_CAMBIO') {
        // La empresa publicó otra versión mientras la leía: se muestra la nueva, con el porqué
        await this.abrirAviso();
        this.vista.mostrarErrorAviso(error.mensaje);
      } else if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
        await this.prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
      } else {
        this.vista.enviandoAviso(false);
        this.vista.mostrarErrorAviso(error.estado === 0 ? SIN_CONEXION : error.mensaje);
      }
    } finally {
      this.aceptandoAviso = false;
    }
  }

  async definirPin(pin, confirmacion) {
    const problema = problemaDePin(pin, confirmacion);
    if (problema) {
      this.vista.mostrarErrorPin(problema);
      return;
    }
    try {
      await this.modelo.definirPin(pin);
      this.vista.reiniciarFormPin();
      this.iniciarSesion();   // vuelve a pedir el perfil: ya sin PIN temporal, muestra el QR
    } catch (error) {
      if (error.estado === 401) {
        await this.prepararLogin(error.mensaje);
      } else {
        this.vista.mostrarErrorPin(error.estado === 0 ? SIN_CONEXION : error.mensaje);
      }
    }
  }

  async salir() {
    this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    this.modelo.cierrePendiente = true;
    this.mostrar('cargando');
    try {
      await this.modelo.salir();
      this.modelo.cierrePendiente = false;
      await this.prepararLogin();
    } catch {
      this.sinConexion(() => this.iniciarSesion());   // iniciarSesion() completa el cierre antes que nada
    }
  }

  // ---------- QR ----------
  /** Cada pedido de token también revisa la red; el servidor indica cuándo pedir el siguiente. */
  async refrescar() {
    if (this.vista.estaOculta() || this.vistaActual !== 'qr') {
      return;
    }
    this.reloj.cancelar(this.temporizador);
    const mio = this.ciclo;
    try {
      const respuesta = await this.modelo.token();
      if (mio !== this.ciclo) return;
      this.reintentos = 0;
      this.pintar(respuesta);
      this.programar(respuesta.renovarEnSegundos);
    } catch (error) {
      if (mio !== this.ciclo) return;
      if (['PIN_TEMPORAL', 'MARCA_DESDE_SU_PC', 'AVISO_PENDIENTE'].includes(error.motivo)) {
        // le restablecieron el PIN, lo pasaron a marcar desde su PC o hay un aviso nuevo: se vuelve a pedir el perfil
        this.iniciarSesion();
      } else if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
        await this.prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
      } else {
        this.sinConexion(() => this.iniciarSesion());
      }
    }
  }

  programar(segundos) {
    this.vista.mostrarRenovacion(segundos);
    this.temporizador = this.reloj.despues(() => this.refrescar(), segundos * 1000);
  }

  pintar({ token, estadoRed, renovarEnSegundos }) {
    this.reloj.cancelar(this.ocultador);
    this.vista.mostrarEstadoRed(estadoRed);
    if (estadoRed === 'FUERA_DE_RED') {
      this.vista.ocultarQr();
      return;
    }
    this.vista.mostrarQr(token);
    // Si el siguiente no llega a tiempo, no se queda en pantalla un QR vencido
    this.ocultador = this.reloj.despues(() => this.vista.ocultarQr(), (renovarEnSegundos + MARGEN_OCULTAR_S) * 1000);
  }

  // ---------- Marcar (modo escritorio) ----------
  /**
   * Ubicación en paralelo → escanear el QR de la PC (cámara trasera) → selfie (cámara frontal) → enviar.
   * Sin ubicación o sin foto igual se envía: el servidor decide (fuera de zona, sin foto).
   */
  async marcar() {
    if (this.marcando || this.vistaActual !== 'marcar') return;
    this.marcando = true;
    const mio = this.nuevoCiclo();
    const ubicacion = this.sensores.ubicacion();
    try {
      // Desde casa (teletrabajo, sin PC) no hay QR que escanear
      let token = null;
      if (!this.desdeCasa) {
        this.vista.mostrarPasoMarcar('escaneando');
        try {
          token = await this.vista.escanear(esTokenDeAsistencia);
        } catch {
          if (mio === this.ciclo) this.vista.mostrarErrorMarcar(SIN_CAMARA);
          return;
        }
        if (mio !== this.ciclo) return;
        if (!token) {   // canceló
          this.vista.mostrarPasoMarcar('listo');
          return;
        }
      }
      this.vista.mostrarPasoMarcar('foto');
      const foto = await this.vista.tomarSelfie();
      if (mio !== this.ciclo) return;
      this.vista.mostrarPasoMarcar('enviando');
      const lugar = await ubicacion.mejor();   // la más precisa que haya llegado mientras escaneaba
      const datos = {
        latitud: lugar.latitud ?? null,
        longitud: lugar.longitud ?? null,
        precisionM: lugar.precisionM ?? null,
        foto,
      };
      const resultado = this.desdeCasa
        ? await this.modelo.marcarDesdeCasa(datos)
        : await this.modelo.marcar({ token, ...datos });
      if (mio !== this.ciclo) return;
      this.vista.mostrarMarcado(resultado, avisoDeZona(resultado, lugar));
      this.cargarHoy();
      this.temporizador = this.reloj.despues(() => {
        if (mio === this.ciclo) this.vista.mostrarPasoMarcar('listo');
      }, MOSTRAR_RESULTADO_S * 1000);
    } catch (error) {
      if (mio === this.ciclo) await this.errorAlMarcar(error);
    } finally {
      this.marcando = false;
      ubicacion.detener();
      this.vista.cancelarEscaneo();
    }
  }

  // ---------- Hoy y mis marcaciones (lo mismo que ve RR. HH.) ----------
  /** La línea de hoy bajo la credencial. Si falla, simplemente no se muestra: nunca estorba para marcar. */
  async cargarHoy() {
    const mio = this.ciclo;
    try {
      const hoy = await this.modelo.miHoy();
      if (mio === this.ciclo) this.vista.mostrarHoy(lineaDeHoy(hoy));
    } catch {
      if (mio === this.ciclo) this.vista.mostrarHoy(null);
    }
  }

  /** El mes actual lo dice el servidor (sin «mes»), no el reloj del celular, que puede estar mal. */
  abrirMisMarcaciones() {
    if (this.marcando) return undefined;
    this.meses = [];
    this.mesVisto = 0;
    this.mostrar('mis-marcaciones');
    return this.cargarMes();
  }

  /** paso: -1 = el mes anterior, 1 = el siguiente; nunca fuera de los que puede ver. */
  cambiarMes(paso) {
    if (!this.meses.length) return this.cargarMes();   // el primero no llegó (sin conexión): se reintenta
    const indice = this.mesVisto - paso;
    if (indice < 0 || indice >= this.meses.length) return undefined;
    this.mesVisto = indice;
    return this.cargarMes();
  }

  async cargarMes() {
    const mio = this.nuevoCiclo();   // un toque rápido en ‹ › descarta la respuesta anterior
    const mes = this.meses[this.mesVisto] ?? null;   // null: el que el servidor considera actual
    this.vista.mostrarErrorMes(null);
    try {
      const datos = await this.modelo.miMes(mes);
      if (mio !== this.ciclo) return;
      if (!this.meses.length) this.meses = mesesDisponibles(`${datos.month}-01`);
      this.vista.mostrarMes({ nombre: nombreDelMes(datos.month), totales: totalesDelMes(datos), dias: diasDelMes(datos),
        anterior: this.mesVisto < this.meses.length - 1, siguiente: this.mesVisto > 0 });
    } catch (error) {
      if (mio !== this.ciclo) return;
      if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
        await this.prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
      } else {
        this.vista.mostrarErrorMes(error.estado === 0 ? SIN_CONEXION : error.mensaje);
      }
    }
  }

  async errorAlMarcar(error) {
    if (['PIN_TEMPORAL', 'EMPRESA_EN_MODO_TABLET', 'SIN_TELETRABAJO_HOY', 'MARCA_DESDE_SU_PC', 'AVISO_PENDIENTE']
      .includes(error.motivo)) {
      // le restablecieron el PIN, le cambiaron la forma de marcar, le quitaron el teletrabajo o hay un aviso nuevo:
      // vuelve a pedir el perfil
      this.iniciarSesion();
    } else if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
      await this.prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
    } else {
      this.vista.mostrarErrorMarcar(error.estado === 0 ? SIN_CONEXION : error.mensaje);
    }
  }
}

/** El aviso que acompaña a una marcación fuera de zona (null si fue en la oficina). */
export function avisoDeZona({ fueraDeZona, distanciaM, sede, otraSede, teletrabajo, sinUbicacion }, lugar) {
  if (otraSede) return `Quedó registrada en otra sede: ${sede}.`;
  if (sinUbicacion || (teletrabajo && fueraDeZona)) {
    return PROBLEMAS_UBICACION[lugar.problema] ?? 'Quedó registrada sin ubicación.';
  }
  if (teletrabajo) return 'Quedó registrada como teletrabajo.';
  if (sinUbicacion === false) return null;   // desde casa, pero cayó en su sede: cuenta como su sede
  if (!fueraDeZona) return null;
  if (lugar.problema) return PROBLEMAS_UBICACION[lugar.problema];
  const lejos = distanciaM >= 1000 ? `${(distanciaM / 1000).toFixed(1)} km` : `${distanciaM} m`;
  return `Quedó registrada como «fuera de zona»: estabas a ${lejos} de la oficina.`;
}

/** «v·3e43170 · app ac16e2», y «(se está actualizando)» si el código del teléfono no es el del servidor. */
export function textoDeVersion({ version }, local, desactualizada) {
  if (!local) return `v·${version}`;
  return `v·${version} · app ${local.slice(0, 6)}${desactualizada ? ' (se está actualizando)' : ''}`;
}
