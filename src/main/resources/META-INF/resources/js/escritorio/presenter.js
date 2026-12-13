import { problemaDePin } from './model.js';

const MARGEN_OCULTAR_S = 4;           // la vigencia supera a la renovación en ≥ 5 s (lo exige el servidor)
const ESPERAS_REINTENTO_S = [5, 10, 20, 30];
const SIN_CONEXION = 'No pudimos conectar con el servidor. Intenta nuevamente.';
const ENLACE_NO_VALIDO = 'El enlace de tu empresa no es válido. Pide uno nuevo.';
const EMPRESA_EN_TABLET = 'Tu empresa marca con la tablet de la entrada: usa MarcaQR en tu celular.';

const RELOJ = { despues: (f, ms) => setTimeout(f, ms), cancelar: (id) => clearTimeout(id) };

/**
 * La PC del empleado: cargando → login / pin / qr / sin-conexion / sin-empresa.
 * Como en el celular, cada cambio de pantalla abre un «ciclo» y se descartan las respuestas de ciclos anteriores.
 * A diferencia del celular no hay service worker ni ubicación: la PC solo muestra el QR que rota.
 */
export class EscritorioPresenter {
  vistaActual = 'cargando';
  ciclo = 0;
  temporizador = null;
  ocultador = null;
  reintentos = 0;
  reintentar = () => this.iniciarSesion();

  constructor(vista, modelo, reloj = RELOJ) {
    this.vista = vista;
    this.modelo = modelo;
    this.reloj = reloj;
  }

  iniciar() {
    const v = this.vista;
    v.alIngresar((codigo, pin) => this.ingresar(codigo, pin));
    v.alDefinirPin((pin, confirmacion) => this.definirPin(pin, confirmacion));
    v.alSalir(() => this.salir());
    v.alReintentarConexion(() => this.reintentarAhora());
    v.alCambiarVisibilidad((oculta) => this.cambioDeVisibilidad(oculta));
    v.alConectar(() => {
      if (this.vistaActual === 'sin-conexion') this.reintentarAhora();
    });
    v.iniciarReloj();
    return this.iniciarSesion();
  }

  // ---------- Ciclo ----------
  mostrar(vista) {
    this.vistaActual = vista;
    this.vista.mostrar(vista);
  }

  nuevoCiclo() {
    this.ciclo++;
    this.reloj.cancelar(this.temporizador);
    this.reloj.cancelar(this.ocultador);
    return this.ciclo;
  }

  vaciarPantalla() {
    this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    this.mostrar('cargando');
  }

  reintentarAhora() {
    this.reintentos = 0;
    this.reintentar();
  }

  cambioDeVisibilidad(oculta) {
    if (oculta) {
      if (this.vistaActual === 'qr') this.vaciarPantalla();   // sin pestaña visible no se piden códigos
    } else if (this.vistaActual === 'cargando' || this.vistaActual === 'sin-conexion') {
      this.reintentos = 0;
      this.iniciarSesion();
    }
  }

  sinConexion(accion) {
    this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    this.reintentar = accion;
    const espera = ESPERAS_REINTENTO_S[Math.min(this.reintentos, ESPERAS_REINTENTO_S.length - 1)];
    this.reintentos++;
    this.vista.prepararSinConexion(espera);
    this.mostrar('sin-conexion');
    this.temporizador = this.reloj.despues(() => this.reintentar(), espera * 1000);
  }

  /** Errores comunes a todos los pedidos con sesión. */
  async errorDeSesion(error) {
    if (error.motivo === 'EMPRESA_EN_MODO_TABLET') {
      this.mostrarSinEmpresa(EMPRESA_EN_TABLET);
    } else if (error.estado === 401 || error.motivo === 'EMPLEADO_INACTIVO') {
      await this.prepararLogin(error.motivo === 'SESION_INVALIDA' ? null : error.mensaje);
    } else {
      this.sinConexion(() => this.iniciarSesion());
    }
  }

  mostrarSinEmpresa(texto) {
    this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    this.vista.aplicarIdentidad(null);
    if (texto) this.vista.mostrarTextoSinEmpresa(texto);
    this.mostrar('sin-empresa');
  }

  // ---------- Inicio e ingreso ----------
  async iniciarSesion() {
    const mio = this.vaciarYCiclo();
    try {
      const perfil = await this.modelo.perfil();
      if (mio === this.ciclo && !this.vista.estaOculta()) this.entrar(perfil);
    } catch (error) {
      if (mio !== this.ciclo) return;
      await this.errorDeSesion(error);
    }
  }

  vaciarYCiclo() {
    this.vaciarPantalla();
    return this.ciclo;
  }

  /** Ingreso de la empresa del enlace o de la última usada en esta PC; nunca elige otra. */
  async prepararLogin(mensaje = null) {
    const mio = this.nuevoCiclo();
    this.vista.limpiarDatosPersonales();
    const codigo = this.modelo.empresaDelEnlace ?? this.modelo.empresaGuardada;
    if (!codigo) {
      this.mostrarSinEmpresa(null);
      return;
    }
    try {
      const empresa = await this.modelo.empresa(codigo);
      if (mio !== this.ciclo) return;
      if (empresa.punchMode !== 'DESK') {
        this.mostrarSinEmpresa(EMPRESA_EN_TABLET);
        return;
      }
      this.vista.aplicarIdentidad(empresa);
      this.modelo.empresaGuardada = empresa.code;
      this.reintentos = 0;
      this.vista.mostrarErrorLogin(mensaje);
      this.mostrar('login');
    } catch (error) {
      if (mio !== this.ciclo) return;
      if (error.estado === 404) {
        if (codigo === this.modelo.empresaGuardada) this.modelo.empresaGuardada = null;
        this.mostrarSinEmpresa(ENLACE_NO_VALIDO);
      } else {
        this.sinConexion(() => this.prepararLogin(mensaje));
      }
    }
  }

  async ingresar(codigo, pin) {
    this.vista.mostrarErrorLogin(null);
    try {
      const perfil = await this.modelo.ingresar(codigo, pin);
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
    this.reintentos = 0;
    if (perfil.cambiarPin) {
      this.vista.mostrarErrorPin(null);
      this.mostrar('pin');
      return;
    }
    this.mostrar('qr');
    this.refrescar();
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
      this.iniciarSesion();
    } catch (error) {
      if (error.estado === 401) {
        await this.prepararLogin(error.mensaje);
      } else {
        this.vista.mostrarErrorPin(error.estado === 0 ? SIN_CONEXION : error.mensaje);
      }
    }
  }

  async salir() {
    this.vaciarPantalla();
    await this.modelo.salir().catch(() => {});   // sin conexión, la sesión vence sola (8 h sin uso)
    await this.prepararLogin();
  }

  // ---------- QR ----------
  async refrescar() {
    if (this.vista.estaOculta() || this.vistaActual !== 'qr') {
      return;
    }
    this.reloj.cancelar(this.temporizador);
    const mio = this.ciclo;
    try {
      const { token, renovarEnSegundos } = await this.modelo.qr();
      if (mio !== this.ciclo) return;
      this.reintentos = 0;
      this.reloj.cancelar(this.ocultador);
      this.vista.mostrarQr(token);
      // Si el siguiente no llega a tiempo, no se queda en pantalla un QR vencido
      this.ocultador = this.reloj.despues(() => this.vista.ocultarQr(), (renovarEnSegundos + MARGEN_OCULTAR_S) * 1000);
      this.vista.mostrarRenovacion(renovarEnSegundos);
      this.temporizador = this.reloj.despues(() => this.refrescar(), renovarEnSegundos * 1000);
    } catch (error) {
      if (mio !== this.ciclo) return;
      if (error.motivo === 'PIN_TEMPORAL') {
        this.iniciarSesion();   // le restablecieron el PIN: debe definir uno nuevo
      } else {
        await this.errorDeSesion(error);
      }
    }
  }
}
