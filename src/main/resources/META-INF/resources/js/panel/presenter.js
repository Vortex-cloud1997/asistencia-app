import { hoyIso } from '../shared/tiempo.js';
import { csv, indicadores, ordenarPorAtraso, resumir, SUBTITULO } from './reporte.js';

const REFRESCAR_HOY_MS = 30_000;

const RELOJ = { cada: (f, ms) => setInterval(f, ms), parar: (id) => clearInterval(id) };

export class PanelPresenter {
  resumen = [];
  refresco = null;

  constructor(vista, modelo, reloj = RELOJ) {
    this.vista = vista;
    this.modelo = modelo;
    this.reloj = reloj;
  }

  iniciar() {
    this.vista.mostrarSubtitulo(SUBTITULO);
    this.vista.alIngresar((correo, contrasena) => this.ingresar(correo, contrasena));
    this.vista.alSalir(() => this.salir());
    this.vista.alCambiarSeccion((seccion) => this.mostrarSeccion(seccion));
    this.vista.alCambiarFecha(() => this.cargar());
    this.vista.alExportar(() => this.exportar());
    this.vista.alDarDeAlta((datos) => this.darDeAlta(datos));
    this.vista.alAccionEmpleado((accion, empleado) => this.accionEmpleado(accion, empleado));
    return this.revisarSesion();
  }

  // ---------- Sesión ----------
  async revisarSesion() {
    try {
      this.entrar(await this.modelo.perfil());
    } catch (error) {
      this.prepararIngreso(error.estado === 401 ? null : error.mensaje);
    }
  }

  prepararIngreso(mensaje = null) {
    this.reloj.parar(this.refresco);
    this.resumen = [];
    this.vista.olvidarFotos();
    this.vista.vaciarReporte();
    this.vista.mostrarIngreso(mensaje);
  }

  async ingresar(correo, contrasena) {
    try {
      const perfil = await this.modelo.ingresar(correo, contrasena);
      this.vista.limpiarContrasena();
      this.entrar(perfil);
    } catch (error) {
      this.vista.mostrarErrorIngreso(error.mensaje);
    }
  }

  entrar({ name, company }) {
    this.vista.mostrarPanel({ empresa: company.name, administradora: name, fecha: hoyIso() });
    this.mostrarSeccion('asistencia');
    this.cargar();
    this.reloj.parar(this.refresco);
    this.refresco = this.reloj.cada(() => {
      if (this.vista.fecha() === hoyIso()) {
        this.cargar();   // solo el día actual cambia
      }
    }, REFRESCAR_HOY_MS);
  }

  async salir() {
    await this.modelo.salir().catch(() => {});
    this.vista.ocultarPin();
    this.prepararIngreso();
  }

  mostrarSeccion(seccion) {
    this.vista.activarSeccion(seccion);
    if (seccion === 'empleados') {
      this.cargarEmpleados();
    }
  }

  // ---------- Asistencia del día ----------
  async cargar() {
    try {
      const registros = await this.modelo.reporte(this.vista.fecha());
      this.resumen = resumir(registros);
      this.vista.pintarReporte(ordenarPorAtraso(this.resumen), indicadores(this.resumen));
      this.vista.mostrarErrorReporte(null);
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);   // sesión vencida o revocada
        return;
      }
      this.vista.mostrarErrorReporte(error.mensaje);
    }
  }

  exportar() {
    this.vista.descargarCsv(csv(this.resumen), `asistencia-${this.vista.fecha()}.csv`);
  }

  // ---------- Empleados ----------
  async cargarEmpleados() {
    try {
      this.vista.pintarEmpleados(await this.modelo.empleados());
      this.vista.mostrarErrorEmpleados(null);
    } catch (error) {
      this.errorEmpleados(error);
    }
  }

  async darDeAlta(datos) {
    try {
      const creado = await this.modelo.crearEmpleado(datos);
      this.vista.reiniciarFormEmpleado();
      this.vista.mostrarPin(`PIN temporal de ${creado.name} (${creado.code})`, creado.temporaryPin);
      this.cargarEmpleados();
    } catch (error) {
      this.errorEmpleados(error);
    }
  }

  accionEmpleado(accion, { id, name }) {
    switch (accion) {
      case 'restablecer-pin': return this.restablecerPin(id, name);
      case 'dar-de-baja': return this.darDeBaja(id, name);
      case 'reactivar': return this.accionSimple(() => this.modelo.reactivar(id));
      default: return undefined;
    }
  }

  async restablecerPin(id, nombre) {
    if (!this.vista.confirmar(`¿Restablecer el PIN de ${nombre}? Su sesión en el celular se cerrará.`)) return;
    try {
      const { temporaryPin } = await this.modelo.restablecerPin(id);
      this.vista.mostrarPin(`Nuevo PIN temporal de ${nombre}`, temporaryPin);
      this.cargarEmpleados();
    } catch (error) {
      this.errorEmpleados(error);
    }
  }

  async darDeBaja(id, nombre) {
    if (!this.vista.confirmar(`¿Dar de baja a ${nombre}? No podrá ingresar ni marcar; su historial se conserva.`)) return;
    await this.accionSimple(() => this.modelo.darDeBaja(id));
  }

  async accionSimple(llamada) {
    try {
      await llamada();
      this.cargarEmpleados();
    } catch (error) {
      this.errorEmpleados(error);
    }
  }

  errorEmpleados(error) {
    if (error.estado === 401) {
      this.prepararIngreso(error.mensaje);
      return;
    }
    this.vista.mostrarErrorEmpleados(error.mensaje);
  }
}
