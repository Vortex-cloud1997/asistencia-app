import { hoyIso } from '../shared/tiempo.js';
import {
  describirCambio, problemaDeHorario, problemaDeReglas, problemaDeSede, problemaDeTeletrabajo, ROLES,
  TAMANO_HISTORIAL,
} from './model.js';
import { csv, indicadores, ordenarPorAtraso, resumir, subtitulo } from './reporte.js';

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
  /** Sedes de la empresa (se piden una vez y se vuelven a pedir cuando cambian). null = sin pedir. */
  sedes = null;

  constructor(vista, modelo, reloj = RELOJ) {
    this.vista = vista;
    this.modelo = modelo;
    this.reloj = reloj;
  }

  iniciar() {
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
    this.vista.alAgregarSede(() => this.editarSede(null));
    this.vista.alAgregarTeletrabajo((fechas) => this.agregarTeletrabajo(fechas));
    this.vista.alQuitarTeletrabajo((periodo) => this.quitarTeletrabajo(periodo));
    this.vista.alAccionSede((accion, sede) => this.accionSede(accion, sede));
    this.vista.alGuardarSede((datos) => this.guardarSede(datos));
    this.vista.alGuardarReglas((datos) => this.guardarReglas(datos));
    this.vista.alGuardarHorario((datos) => this.guardarHorario(datos));
    this.vista.alCancelarHorario((horario) => this.cancelarHorario(horario));
    this.vista.alVerMasHistorial(() => this.cargarHistorial({ masAntiguos: true }));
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
    this.sedes = null;   // otra sesión puede ser de otra empresa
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
      historial: this.puede('AUDIT_READ'),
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
    } else if (seccion === 'historial') {
      this.cargarHistorial();
    }
  }

  // ---------- Asistencia del día ----------
  async cargar() {
    try {
      const fecha = this.vista.fecha();
      // Los atrasos los calcula el backend con el horario de ese día; si fallan, el reporte se ve igual
      const [registros, atrasos, activas] = await Promise.all([this.modelo.reporte(fecha),
        this.modelo.atrasos(fecha).catch(() => null), this.sedesActivas()]);
      this.vista.mostrarSubtitulo(subtitulo(atrasos));
      this.resumen = resumir(registros, atrasos);
      const resumen = indicadores(this.resumen);
      this.vista.pintarReporte(ordenarPorAtraso(this.resumen), resumen,
        { fueraDeZona: this.modo === 'DESK' || resumen.fueraDeZona > 0, sedes: activas.length > 1 });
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
      const [empleados, activas] = await Promise.all([this.modelo.empleados(), this.sedesActivas()]);
      // Los celulares registrados solo importan si alguien marca desde su PC
      const escritorio = this.modo === 'DESK' || empleados.some((e) => e.punchMode === 'DESK');
      const celulares = escritorio ? await this.modelo.celulares() : [];
      this.vista.prepararAltaSedes(activas);
      this.vista.prepararAltaModo(this.modo);
      this.vista.pintarEmpleados(conSede(conCelular(empleados, celulares), this.sedes), {
        restablecerPin: this.puede('PIN_RESET'),
        bajaYReactivar: this.puede('EMPLOYEE_WRITE'),
        escritorio,
        liberarCelular: escritorio && this.puede('DEVICE_RELEASE'),
        sedes: activas,
        cambiarSede: this.puede('EMPLOYEE_WRITE') && activas.length > 1,
        cambiarModo: this.puede('EMPLOYEE_WRITE'),
        teletrabajo: true,   // todos ven el teletrabajo; solo la ADMIN lo cambia (en el diálogo)
        controlHorario: this.puede('EMPLOYEE_WRITE'),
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

  accionEmpleado(accion, empleado) {
    const { id, name, siteId, punchMode } = empleado;
    switch (accion) {
      case 'restablecer-pin': return this.restablecerPin(id, name);
      case 'dar-de-baja': return this.darDeBaja(id, name);
      case 'reactivar': return this.accionSimple(() => this.modelo.reactivar(id));
      case 'liberar-celular': return this.liberarCelular(id, name);
      case 'cambiar-sede': return this.accionSimple(() => this.modelo.cambiarSede(id, siteId));
      case 'cambiar-modo': return this.cambiarModo(id, name, punchMode);
      case 'teletrabajo': return this.abrirTeletrabajo(empleado);
      case 'control-horario': return this.cambiarControlHorario(empleado);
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

  // ---------- Teletrabajo ----------
  async abrirTeletrabajo(empleado) {
    this.empleadoEnTeletrabajo = empleado;
    try {
      const periodos = await this.modelo.teletrabajo(empleado.id);
      this.vista.mostrarTeletrabajo(empleado, periodos, this.puede('REMOTE_WORK_MANAGE'), hoyIso());
    } catch (error) {
      this.errorEmpleados(error);
    }
  }

  async agregarTeletrabajo(fechas) {
    const problema = problemaDeTeletrabajo(fechas, hoyIso());
    if (problema) {
      this.vista.mostrarErrorTeletrabajo(problema);
      return;
    }
    try {
      await this.modelo.agregarTeletrabajo(this.empleadoEnTeletrabajo.id, fechas);
      this.vista.mostrarErrorTeletrabajo(null);
      this.vista.limpiarFormTeletrabajo();
      await this.abrirTeletrabajo(this.empleadoEnTeletrabajo);
      this.cargarEmpleados();   // el chip «Teletrabajo hasta…»
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorTeletrabajo(error.mensaje);
    }
  }

  async quitarTeletrabajo(periodo) {
    if (!this.vista.confirmar('¿Quitar este período de teletrabajo? Si está en curso, desde ya marca en su sede. Las marcaciones ya hechas no cambian.')) return;
    try {
      await this.modelo.quitarTeletrabajo(periodo.id);
      await this.abrirTeletrabajo(this.empleadoEnTeletrabajo);
      this.cargarEmpleados();
    } catch (error) {
      this.vista.mostrarErrorTeletrabajo(error.mensaje);
    }
  }

  async cambiarModo(id, nombre, modo) {
    const aviso = modo === 'DESK'
      ? `¿${nombre} marcará desde su PC? Su celular quedará registrado la próxima vez que ingrese.`
      : `¿${nombre} marcará con la tablet? Su sesión en la PC se cerrará.`;
    if (!this.vista.confirmar(aviso)) {
      this.cargarEmpleados();   // devuelve el selector a su valor
      return;
    }
    await this.accionSimple(() => this.modelo.cambiarModo(id, modo));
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

  // ---------- Sedes (las ven todos los roles: empleados y reporte) ----------
  async sedesActivas() {
    if (!this.sedes) {
      this.sedes = await this.modelo.sedes().catch(() => []);
    }
    return this.sedes.filter((s) => s.active);
  }

  // ---------- Configuración: cómo marca la empresa y sus sedes ----------
  async cargarConfiguracion() {
    try {
      this.sedes = null;
      const [ajustes, reglas, horario] = await Promise.all(
        [this.modelo.ajustesMarcacion(), this.modelo.reglas(), this.modelo.horario(), this.sedesActivas()]);
      this.ajustes = ajustes;
      this.reglas = reglas;
      this.horario = horario;
      this.vista.mostrarHorario(horario);
      this.vista.mostrarConfiguracion(this.ajustes);
      this.vista.mostrarReglas(this.reglas);
      this.vista.pintarSedes(this.sedes);
      this.vista.mostrarErrorConfiguracion(null);
    } catch (error) {
      this.errorConfiguracion(error);
    }
  }

  /** datos: { modo }. El modo escritorio usa la ubicación de la sede principal. */
  async guardarModo({ modo }) {
    this.vista.mostrarExitoConfiguracion(null);
    try {
      if (modo === 'DESK') {
        const principal = (this.sedes ?? []).find((s) => s.main);
        if (principal?.latitude == null) {
          this.vista.mostrarErrorConfiguracion(
            'Primero ubica la sede principal en el mapa: «Editar» en la lista de sedes, abajo.');
          return;
        }
        this.ajustes = await this.modelo.activarEscritorio(
          { latitud: principal.latitude, longitud: principal.longitude, radio: principal.radiusM });
        this.modo = 'DESK';
        this.vista.mostrarConfiguracion(this.ajustes);
        this.vista.mostrarExitoConfiguracion('Listo: los empleados nuevos marcarán desde su PC. A los demás puedes cambiarlos en Empleados.');
      } else if (this.ajustes?.punchMode === 'DESK') {
        if (!this.vista.confirmar('¿Los empleados nuevos marcarán con la tablet? Los actuales siguen como están.')) return;
        await this.modelo.volverATablet();
        this.modo = 'TABLET';
        await this.cargarConfiguracion();
        this.vista.mostrarExitoConfiguracion('Listo: los empleados nuevos marcarán con la tablet.');
      } else {
        this.vista.mostrarExitoConfiguracion('No hay cambios: los empleados nuevos ya marcan con la tablet.');
      }
      this.vista.mostrarErrorConfiguracion(null);
    } catch (error) {
      this.errorConfiguracion(error);
    }
  }

  editarSede(sede) {
    this.vista.mostrarErrorSedes(null);
    this.vista.abrirEditorSede(sede);
  }

  /** datos: { id, nombre, conUbicacion, latitud, longitud, radio } del editor y su mapa. */
  async guardarSede(datos) {
    const problema = problemaDeSede(datos);
    if (problema) {
      this.vista.mostrarErrorSede(problema);
      return;
    }
    try {
      await this.modelo.guardarSede(datos);
      this.vista.cerrarEditorSede();
      await this.cargarConfiguracion();
      this.vista.mostrarExitoConfiguracion(`Listo: sede «${datos.nombre.trim()}» guardada.`);
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorSede(error.mensaje);
    }
  }

  async accionSede(accion, sede) {
    if (accion === 'editar') {
      this.editarSede(sede);
      return;
    }
    if (accion === 'desactivar'
      && !this.vista.confirmar(`¿Desactivar «${sede.name}»? Dejará de contar al ubicar las marcaciones; su historial se conserva.`)) {
      return;
    }
    try {
      await (accion === 'desactivar' ? this.modelo.desactivarSede(sede.id) : this.modelo.reactivarSede(sede.id));
      await this.cargarConfiguracion();
      this.vista.mostrarErrorSedes(null);
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorSedes(error.mensaje);
    }
  }

  // ---------- Reglas de marcación ----------
  /** datos: { intervalo, jornada, fueraDeZona, validarRed } del formulario. Va con la versión que se leyó. */
  async guardarReglas(datos) {
    this.vista.mostrarExitoReglas(null);
    const problema = problemaDeReglas(datos);
    if (problema) {
      this.vista.mostrarErrorReglas(problema);
      return;
    }
    try {
      const antes = this.reglas?.version;
      this.reglas = await this.modelo.guardarReglas({ ...datos, version: this.reglas?.version ?? 0 });
      this.vista.mostrarReglas(this.reglas);
      this.vista.mostrarErrorReglas(null);
      this.vista.mostrarExitoReglas(this.reglas.version === antes
        ? 'No hay cambios.'
        : 'Listo: reglas guardadas. El cambio quedó en el Historial.');
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorReglas(error.mensaje);
      if (error.motivo === 'REGLAS_CAMBIARON') {
        // Otra administradora guardó antes: se muestran las suyas (el mensaje del servidor lo explica)
        this.reglas = await this.modelo.reglas().catch(() => this.reglas);
        this.vista.mostrarReglas(this.reglas);
      }
    }
  }

  // ---------- Horario de la empresa ----------
  /** datos: { desde, tolerancia, dias: [{ dia, entrada, salida }] } (solo los días que se trabajan). */
  async guardarHorario(datos) {
    this.vista.mostrarExitoHorario(null);
    const problema = problemaDeHorario(datos, this.horario?.today ?? hoyIso());
    if (problema) {
      this.vista.mostrarErrorHorario(problema);
      return;
    }
    try {
      await this.modelo.guardarHorario(datos);
      this.horario = await this.modelo.horario();
      this.vista.mostrarHorario(this.horario);
      this.vista.mostrarErrorHorario(null);
      this.vista.mostrarExitoHorario(datos.desde === this.horario.today
        ? 'Listo: el horario rige desde hoy. El cambio quedó en el Historial.'
        : 'Listo: horario programado. Hasta esa fecha sigue el actual. El cambio quedó en el Historial.');
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorHorario(error.mensaje);
    }
  }

  async cancelarHorario(horario) {
    if (!this.vista.confirmar('¿Cancelar este horario programado? Seguirá rigiendo el actual.')) return;
    try {
      await this.modelo.cancelarHorario(horario.id);
      this.horario = await this.modelo.horario();
      this.vista.mostrarHorario(this.horario);
      this.vista.mostrarErrorHorario(null);
      this.vista.mostrarExitoHorario('Listo: horario programado cancelado.');
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorHorario(error.mensaje);
    }
  }

  /** Cargos de confianza: sin control de horario no generan atraso. */
  async cambiarControlHorario({ id, name, attendanceControlled }) {
    const controlado = attendanceControlled !== false;
    const pregunta = controlado
      ? `¿Quitar el control de horario a ${name}? Podrá marcar o no, pero nunca tendrá atraso.`
      : `¿Volver a controlar el horario de ${name}? Sus atrasos se calcularán de nuevo.`;
    if (!this.vista.confirmar(pregunta)) return;
    return this.accionSimple(() => this.modelo.cambiarControlHorario(id, !controlado));
  }

  // ---------- Historial de cambios ----------
  /** masAntiguos: «Ver más» trae la página siguiente y la suma al final. */
  async cargarHistorial({ masAntiguos = false } = {}) {
    this.paginaHistorial = masAntiguos ? (this.paginaHistorial ?? 0) + 1 : 0;
    try {
      const entradas = await this.modelo.historial(this.paginaHistorial);
      this.vista.pintarHistorial(entradas.map((e) => ({ fecha: e.at, quien: quienHizo(e), ...describirCambio(e) })),
        { agregar: masAntiguos, hayMas: entradas.length === TAMANO_HISTORIAL });
      this.vista.mostrarErrorHistorial(null);
    } catch (error) {
      if (masAntiguos) this.paginaHistorial -= 1;
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorHistorial(error.mensaje);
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

/** A cada empleado le agrega el nombre de su sede. */
export function conSede(empleados, sedes) {
  const nombres = new Map((sedes ?? []).map((s) => [s.id, s.name]));
  return empleados.map((e) => ({ ...e, sede: nombres.get(e.siteId) ?? null }));
}

/** El operador no es una persona de la empresa: se dice así para que nadie busque a quién le pertenece. */
function quienHizo({ actorType, actorName }) {
  return actorType === 'OPERATOR' ? 'Operador del sistema' : actorName;
}
