import { hoyIso } from '../shared/tiempo.js';
import { problemaDeUbicacion, ROLES } from './model.js';
import { csv, indicadores, ordenarPorAtraso, resumir, SUBTITULO } from './reporte.js';

const REFRESCAR_HOY_MS = 30_000;

const RELOJ = { cada: (f, ms) => setInterval(f, ms), parar: (id) => clearInterval(id) };

export class PanelPresenter {
  resumen = [];
  refresco = null;
  /** De la sesión: correo y permisos de su rol. El panel oculta lo que no puede; el servidor valida siempre. */
  perfil = { correo: null, permisos: new Set() };

  /** TABLET o DESK. En el modo escritorio la lista de empleados muestra su celular registrado. */
  modo = 'TABLET';
  /** Último modo leído del servidor: { punchMode, latitude, longitude, radiusM }. */
  ajustes = null;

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
    this.vista.alCrearAdministradora((datos) => this.crearAdministradora(datos));
    this.vista.alAccionAdministradora((accion, administradora, valor) =>
      this.accionAdministradora(accion, administradora, valor));
    this.vista.alGuardarModo((datos) => this.guardarModo(datos));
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
    this.perfil = { correo: null, permisos: new Set() };
    this.ajustes = null;
    this.vista.olvidarFotos();
    this.vista.vaciarReporte();
    this.vista.ocultarEnlace();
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

  puede(permiso) {
    return this.perfil.permisos.has(permiso);
  }

  entrar({ name, email, company, permissions = [] }) {
    this.perfil = { correo: email, permisos: new Set(permissions) };
    this.modo = company.punchMode ?? 'TABLET';
    this.vista.mostrarPanel({ empresa: company.name, administradora: name, fecha: hoyIso() });
    this.vista.aplicarPermisos({
      altaEmpleados: this.puede('EMPLOYEE_WRITE'),
      administradoras: this.puede('ADMIN_MANAGE'),
      configuracion: this.puede('COMPANY_SETTINGS'),
    });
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
    this.vista.ocultarEnlace();
    this.prepararIngreso();
  }

  mostrarSeccion(seccion) {
    this.vista.activarSeccion(seccion);
    if (seccion === 'empleados') {
      this.cargarEmpleados();
    } else if (seccion === 'administradoras') {
      this.cargarAdministradoras();
    } else if (seccion === 'configuracion') {
      this.cargarConfiguracion();
    }
  }

  // ---------- Asistencia del día ----------
  async cargar() {
    try {
      const registros = await this.modelo.reporte(this.vista.fecha());
      this.resumen = resumir(registros);
      const resumen = indicadores(this.resumen);
      this.vista.pintarReporte(ordenarPorAtraso(this.resumen), resumen,
        { fueraDeZona: this.modo === 'DESK' || resumen.fueraDeZona > 0 });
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
      const escritorio = this.modo === 'DESK';
      const [empleados, celulares] = await Promise.all([
        this.modelo.empleados(),
        escritorio ? this.modelo.celulares() : [],
      ]);
      this.vista.pintarEmpleados(conCelular(empleados, celulares), {
        restablecerPin: this.puede('PIN_RESET'),
        bajaYReactivar: this.puede('EMPLOYEE_WRITE'),
        escritorio,
        liberarCelular: escritorio && this.puede('DEVICE_RELEASE'),
      });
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
      case 'liberar-celular': return this.liberarCelular(id, name);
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

  async liberarCelular(id, nombre) {
    if (!this.vista.confirmar(`¿Liberar el celular de ${nombre}? Su sesión en ese celular se cerrará `
      + 'y el próximo celular con el que ingrese quedará registrado.')) return;
    await this.accionSimple(() => this.modelo.liberarCelular(id));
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

  // ---------- Administradoras ----------
  async cargarAdministradoras() {
    try {
      this.vista.pintarAdministradoras(await this.modelo.administradoras(), this.perfil.correo);
      this.vista.mostrarErrorAdministradoras(null);
    } catch (error) {
      this.errorAdministradoras(error);
    }
  }

  async crearAdministradora(datos) {
    try {
      const creada = await this.modelo.crearAdministradora(datos);
      this.vista.reiniciarFormAdministradora();
      this.vista.mostrarEnlace(`Enlace de activación de ${creada.name}`, creada.activationLink);
      this.cargarAdministradoras();
    } catch (error) {
      this.errorAdministradoras(error);
    }
  }

  /** accion: 'rol' (valor = rol nuevo) | 'enlace' | 'baja' */
  async accionAdministradora(accion, { id, name }, valor) {
    try {
      if (accion === 'rol') {
        if (!this.vista.confirmar(`¿Cambiar el rol de ${name} a ${ROLES[valor]}?`)) {
          this.cargarAdministradoras();   // devuelve el selector a su valor
          return;
        }
        await this.modelo.cambiarRol(id, valor);
      } else if (accion === 'enlace') {
        const { link } = await this.modelo.nuevoEnlace(id);
        this.vista.mostrarEnlace(`Nuevo enlace de acceso de ${name}`, link);
      } else if (accion === 'baja') {
        if (!this.vista.confirmar(`¿Dar de baja a ${name}? Se cerrarán sus sesiones.`)) return;
        await this.modelo.darDeBajaAdministradora(id);
      }
      this.cargarAdministradoras();
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      await this.cargarAdministradoras();   // la fila vuelve a su estado real (p. ej. el selector de rol)
      this.vista.mostrarErrorAdministradoras(error.mensaje);
    }
  }

  errorAdministradoras(error) {
    if (error.estado === 401) {
      this.prepararIngreso(error.mensaje);
      return;
    }
    this.vista.mostrarErrorAdministradoras(error.mensaje);
  }

  // ---------- Configuración: cómo marca la empresa ----------
  async cargarConfiguracion() {
    try {
      this.ajustes = await this.modelo.ajustesMarcacion();
      this.vista.mostrarConfiguracion(this.ajustes);
      this.vista.mostrarErrorConfiguracion(null);
    } catch (error) {
      this.errorConfiguracion(error);
    }
  }

  /** datos: { modo, latitud, longitud, radio } leídos del formulario y del mapa. */
  async guardarModo(datos) {
    this.vista.mostrarExitoConfiguracion(null);
    const problema = problemaDeUbicacion(datos);
    if (problema) {
      this.vista.mostrarErrorConfiguracion(problema);
      return;
    }
    try {
      if (datos.modo === 'DESK') {
        this.ajustes = await this.modelo.activarEscritorio(datos);
        this.modo = 'DESK';
        this.vista.mostrarConfiguracion(this.ajustes);
        this.vista.mostrarExitoConfiguracion('Listo: tus empleados marcarán desde su escritorio.');
      } else if (this.ajustes?.punchMode === 'DESK') {
        if (!this.vista.confirmar('¿Volver a la tablet en la entrada? Se descarta la ubicación de la oficina.')) return;
        await this.modelo.volverATablet();
        this.modo = 'TABLET';
        await this.cargarConfiguracion();
        this.vista.mostrarExitoConfiguracion('Listo: tus empleados marcarán con la tablet de la entrada.');
      } else {
        this.vista.mostrarExitoConfiguracion('No hay cambios: ya marcan con la tablet de la entrada.');
      }
      this.vista.mostrarErrorConfiguracion(null);
    } catch (error) {
      this.errorConfiguracion(error);
    }
  }

  errorConfiguracion(error) {
    if (error.estado === 401) {
      this.prepararIngreso(error.mensaje);
      return;
    }
    this.vista.mostrarErrorConfiguracion(error.mensaje);
  }
}

/** A cada empleado le agrega la fecha en que registró su celular (null si no tiene). */
export function conCelular(empleados, celulares) {
  const registrados = new Map(celulares.map((c) => [c.employeeId, c.registeredAt]));
  return empleados.map((e) => ({ ...e, celularDesde: registrados.get(e.id) ?? null }));
}
