import { fechaCorta, hora, hoyIso, sumarDias } from '../shared/tiempo.js';
import {
  ACCIONES, DIAS_ATRAS_INGRESO, DIAS_ADELANTE_INGRESO, MOTIVOS_CORRECCION, periodoLaboral, problemaDeCorreccionPeriodo,
  problemaDeFeriado, problemaDeMarcaManual, problemaDePermiso, describirCambio, filtrarEmpleados, problemaDeFiltroHistorial, problemaDeHorario, problemaDeReglas,
  problemaDeAviso, problemaDeSede, problemaDeTeletrabajo, ROLES, TAMANO_HISTORIAL, textoAcuseAviso,
} from './model.js';
import {
  csv, csvMarcas, csvPeriodo, DIAS_MAXIMOS_MARCAS, filaDeMarca, filtrarFilas, indicadores, MARCAS_EN_PANTALLA,
  ordenarPorAtraso, periodoPredefinido, problemaDePeriodo, resumir, subtitulo,
  ordenarNovedades, siguienteOrden,
} from './reporte.js';

const REFRESCAR_HOY_MS = 30_000;

/** Al publicar con menos días, se dice claro que lo más antiguo se borra esa madrugada y no se recupera. */
export function confirmacionAviso(diasNuevos, diasAntes) {
  const base = '¿Publicar esta versión del aviso? Todos los empleados deberán leerla y tocar «Entendido» antes de '
    + 'su próxima marca. La versión anterior queda guardada.';
  if (diasAntes == null || diasNuevos >= diasAntes) return base;
  return `${base} Bajas de ${diasAntes} a ${diasNuevos} días: las fotos y ubicaciones de más de ${diasNuevos} días `
    + 'se borrarán esta madrugada y no se pueden recuperar.';
}

const RELOJ = { cada: (f, ms) => setInterval(f, ms), parar: (id) => clearInterval(id) };

export class PanelPresenter {
  resumen = [];
  refresco = null;
  /** Lo que la administradora eligió ver en Asistencia: { texto, estado } (estado null = todos). */
  filtro = { texto: '', estado: null };
  /** Qué mostrar en el reporte además de las filas (se calcula al cargar). */
  mostrarReporte = {};
  /** Empleados tal como llegaron (con sede y celular) y lo que se busca en la lista. */
  empleados = [];
  busquedaEmpleados = '';
  permitidasEmpleados = {};
  /** Marcaciones crudas: los filtros ({ desde, hasta, empleadoId, sedeId }) y lo que trajo el backend. */
  filtroMarcas = null;
  marcas = null;
  /** Asistencia: 'DIA' (el reporte del día), 'PERIODO' (resumen para la nómina) o 'MARCAS' (una por una). */
  vistaAsistencia = 'DIA';
  periodo = null;   // { desde, hasta }
  resumenPeriodo = null;
  /** Orden de la tabla de novedades (solo en pantalla). */
  ordenPeriodo = { columna: 'name', ascendente: true };
  sedesVariasPeriodo = false;
  /** Feriados: el año que se está viendo (null = el actual). */
  anioFeriados = null;
  /** Historial: lo que se filtra ({ accion, empleadoId, desde, hasta }; vacío = todo). */
  filtroHistorial = {};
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
    this.vista.alCambiarDia((dias) => this.cambiarDia(dias));
    this.vista.alIrAHoy(() => this.irAHoy());
    this.vista.alFiltrarAsistencia((cambio) => this.filtrarAsistencia(cambio));
    this.vista.alBuscarEmpleado((texto) => this.buscarEmpleado(texto));
    this.vista.alDescartarConfiguracion(() => this.cargarConfiguracion());
    this.vista.alCambiarVistaAsistencia((vista) => this.cambiarVistaAsistencia(vista));
    this.vista.alElegirPeriodo((eleccion) => this.elegirPeriodo(eleccion));
    this.vista.alExportarPeriodo(() => this.exportarPeriodo());
    this.vista.alOrdenarPeriodo((columna) => this.ordenarPeriodo(columna));
    this.vista.alFiltrarMarcas((cambio) => this.filtrarMarcas(cambio));
    this.vista.alExportarMarcas(() => this.exportarMarcas());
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
    this.vista.alCorregirPeriodo((periodo, fechas) => this.corregirPeriodo(periodo, fechas));
    this.vista.alCorrecciones({
      cambiarDia: (dia) => this.cargarMarcasDelDia(dia),
      agregar: (datos) => this.agregarMarcaManual(datos),
      anular: (marca) => this.anularMarca(marca),
    });
    this.vista.alPermisos({
      registrar: (datos) => this.registrarPermiso(datos),
      anular: (permiso) => this.anularPermiso(permiso),
    });
    this.vista.alAccionSede((accion, sede) => this.accionSede(accion, sede));
    this.vista.alGuardarSede((datos) => this.guardarSede(datos));
    this.vista.alGuardarReglas((datos) => this.guardarReglas(datos));
    this.vista.alAviso({
      verPrevia: (borrador) => this.verPreviaAviso(borrador),
      publicar: (borrador) => this.publicarAviso(borrador),
    });
    this.vista.alGuardarHorario((datos) => this.guardarHorario(datos));
    this.vista.alCancelarHorario((horario) => this.cancelarHorario(horario));
    this.vista.alVerMasHistorial(() => this.cargarHistorial({ masAntiguos: true }));
    this.vista.alFiltrarHistorial((filtro) => this.filtrarHistorial(filtro));
    this.vista.alFeriados({
      cambiarAnio: (delta) => this.cambiarAnioFeriados(delta),
      importar: () => this.importarFeriados(),
      guardar: (datos) => this.guardarFeriado(datos),
      quitar: (feriado) => this.quitarFeriado(feriado),
    });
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

  entrar({ name, email, role, company, permissions = [] }) {
    this.perfil = { correo: email, permisos: new Set(permissions) };
    this.modo = company.punchMode ?? 'TABLET';
    this.vista.mostrarPanel({ empresa: company.name, administradora: name, rol: ROLES[role] ?? '', fecha: hoyIso() });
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
      if (this.vistaAsistencia === 'DIA' && this.vista.fecha() === hoyIso()) {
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
      this.prepararFiltrosHistorial();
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
      const hoy = hoyIso();
      this.vista.mostrarNavegacionFecha({ esHoy: fecha === hoy, puedeAvanzar: fecha < hoy });
      this.vista.mostrarSubtitulo(subtitulo(atrasos));
      this.resumen = resumir(registros, atrasos);
      const resumen = indicadores(this.resumen);
      this.mostrarReporte = { fueraDeZona: this.modo === 'DESK' || resumen.fueraDeZona > 0, sedes: activas.length > 1,
        sinMarcar: Boolean(atrasos?.configured && atrasos.workingDay),
        noLaborable: Boolean(atrasos?.configured && !atrasos.workingDay) };
      this.pintarAsistencia();
      this.vista.mostrarActualizado({ enVivo: fecha === hoy, hora: hora(Date.now()) });
      this.vista.mostrarErrorReporte(null);
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);   // sesión vencida o revocada
        return;
      }
      this.vista.mostrarErrorReporte(error.mensaje);
    }
  }

  /** Pinta lo que se eligió ver; el resumen de arriba siempre es del día completo. */
  pintarAsistencia() {
    const filas = filtrarFilas(ordenarPorAtraso(this.resumen), this.filtro);
    this.vista.pintarReporte(filas, indicadores(this.resumen),
      { ...this.mostrarReporte, filtro: this.filtro, total: this.resumen.length });
  }

  /** cambio: { texto } o { estado } (el mismo estado otra vez lo quita). */
  filtrarAsistencia(cambio) {
    const estado = 'estado' in cambio
      ? (cambio.estado === this.filtro.estado ? null : cambio.estado)
      : this.filtro.estado;
    this.filtro = { texto: cambio.texto ?? this.filtro.texto, estado };
    this.pintarAsistencia();
  }

  cambiarDia(dias) {
    this.vista.ponerFecha(sumarDias(this.vista.fecha(), dias));
    return this.cargar();
  }

  irAHoy() {
    this.vista.ponerFecha(hoyIso());
    return this.cargar();
  }

  exportar() {
    this.vista.descargarCsv(csv(this.resumen), `asistencia-${this.vista.fecha()}.csv`);
  }

  // ---------- Resumen por período (nómina) ----------
  cambiarVistaAsistencia(vista) {
    this.vistaAsistencia = vista;
    this.vista.mostrarVistaAsistencia(vista);
    if (vista === 'PERIODO') {
      if (!this.periodo) this.periodo = periodoPredefinido('ESTE_MES', hoyIso());
      this.vista.mostrarPeriodo(this.periodo);
      return this.cargarPeriodo();
    }
    if (vista === 'MARCAS') return this.abrirMarcas();
    return this.cargar();
  }

  /** eleccion: { predefinido: 'ESTE_MES' | 'MES_PASADO' | 'ULTIMOS_7' } o { desde, hasta }. */
  elegirPeriodo(eleccion) {
    const periodo = eleccion.predefinido ? periodoPredefinido(eleccion.predefinido, hoyIso()) : eleccion;
    const problema = problemaDePeriodo(periodo);
    if (problema) {
      this.vista.mostrarErrorPeriodo(problema);
      return undefined;
    }
    this.periodo = periodo;
    this.vista.mostrarPeriodo(periodo);
    return this.cargarPeriodo();
  }

  async cargarPeriodo() {
    try {
      const [resumen, activas] = await Promise.all(
        [this.modelo.resumenPeriodo(this.periodo.desde, this.periodo.hasta), this.sedesActivas()]);
      this.resumenPeriodo = resumen;
      this.sedesVariasPeriodo = activas.length > 1;
      this.pintarPeriodo();
      this.vista.mostrarErrorPeriodo(null);
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorPeriodo(error.mensaje);
    }
  }

  pintarPeriodo() {
    if (!this.resumenPeriodo) return;
    const employees = ordenarNovedades(this.resumenPeriodo.employees, this.ordenPeriodo);
    this.vista.pintarPeriodo({ ...this.resumenPeriodo, employees },
      { sedes: this.sedes ?? [], variasSedes: this.sedesVariasPeriodo, orden: this.ordenPeriodo });
  }

  /** Tocar un encabezado ordena por esa columna; tocarlo otra vez invierte el sentido. */
  ordenarPeriodo(columna) {
    this.ordenPeriodo = siguienteOrden(this.ordenPeriodo, columna);
    this.pintarPeriodo();
  }

  exportarPeriodo() {
    if (!this.resumenPeriodo) return;
    const { from, to, employees } = this.resumenPeriodo;
    this.vista.descargarCsv(csvPeriodo(employees, this.sedes ?? []), `novedades-nomina-${from}-a-${to}.csv`);
  }

  // ---------- Marcaciones crudas ----------
  async abrirMarcas() {
    if (!this.filtroMarcas) {
      this.filtroMarcas = { ...periodoPredefinido('ESTE_MES', hoyIso()), empleadoId: null, sedeId: null };
    }
    this.vista.mostrarRangoMarcas(this.filtroMarcas);
    const [empleados, sedes] = await Promise.all([
      this.puede('EMPLOYEE_READ') ? this.modelo.empleados().catch(() => []) : [], this.sedesActivas()]);
    this.vista.prepararFiltrosMarcas(empleados, sedes);
    return this.cargarMarcas();
  }

  /** cambio: { predefinido } (mantiene empleado y sede) o { desde, hasta, empleadoId, sedeId }. */
  filtrarMarcas(cambio) {
    const filtro = cambio.predefinido
      ? { ...this.filtroMarcas, ...periodoPredefinido(cambio.predefinido, hoyIso()) }
      : cambio;
    const problema = problemaDePeriodo(filtro, DIAS_MAXIMOS_MARCAS);
    if (problema) {
      this.vista.mostrarErrorMarcas(problema);
      return undefined;
    }
    this.filtroMarcas = filtro;
    this.vista.mostrarRangoMarcas(filtro);
    return this.cargarMarcas();
  }

  async cargarMarcas() {
    const filtro = this.filtroMarcas;
    try {
      const marcas = await this.modelo.marcaciones(filtro);
      this.marcas = { filtro, lista: marcas };
      const filas = marcas.slice(0, MARCAS_EN_PANTALLA).map((m) => filaDeMarca(m, MOTIVOS_CORRECCION));
      this.vista.pintarMarcas(filas, marcas.length, filtro);
      this.vista.mostrarErrorMarcas(null);
    } catch (error) {
      if (error.estado === 401) {
        this.prepararIngreso(error.mensaje);
        return;
      }
      this.vista.mostrarErrorMarcas(error.mensaje);
    }
  }

  /** Todas las que trajo (no solo las de la pantalla), con el rango en el nombre. */
  exportarMarcas() {
    if (!this.marcas) return;
    const { filtro, lista } = this.marcas;
    this.vista.descargarCsv(csvMarcas(lista, MOTIVOS_CORRECCION), `marcaciones-${filtro.desde}-a-${filtro.hasta}.csv`);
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
      const hoy = hoyIso();
      this.vista.prepararAltaIngreso({ hoy, min: sumarDias(hoy, -DIAS_ATRAS_INGRESO),
        max: sumarDias(hoy, DIAS_ADELANTE_INGRESO) });
      this.empleados = conSede(conCelular(empleados, celulares), this.sedes);
      this.permitidasEmpleados = {
        restablecerPin: this.puede('PIN_RESET'),
        bajaYReactivar: this.puede('EMPLOYEE_WRITE'),
        escritorio,
        liberarCelular: escritorio && this.puede('DEVICE_RELEASE'),
        sedes: activas,
        cambiarSede: this.puede('EMPLOYEE_WRITE') && activas.length > 1,
        cambiarModo: this.puede('EMPLOYEE_WRITE'),
        teletrabajo: true,   // todos ven el teletrabajo; solo la ADMIN lo cambia (en el diálogo)
        controlHorario: this.puede('EMPLOYEE_WRITE'),
        corregirMarcas: this.puede('PUNCH_CORRECT'),
      };
      this.pintarEmpleados();
      this.vista.mostrarErrorEmpleados(null);
    } catch (error) {
      this.errorEmpleados(error);
    }
  }

  pintarEmpleados() {
    this.vista.pintarEmpleados(filtrarEmpleados(this.empleados, this.busquedaEmpleados), this.permitidasEmpleados,
      { buscando: this.busquedaEmpleados.trim() !== '' });
  }

  buscarEmpleado(texto) {
    this.busquedaEmpleados = texto;
    this.pintarEmpleados();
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
      case 'dar-de-baja': return this.darDeBaja(empleado);
      case 'reactivar': return this.reactivar(empleado);
      case 'historial-laboral': return this.mostrarHistorialLaboral(id);
      case 'privacidad': return this.mostrarAcuseAviso(id);
      case 'permisos': return this.abrirPermisos(empleado);
      case 'correcciones': return this.abrirCorrecciones(empleado);
      case 'liberar-celular': return this.liberarCelular(id, name);
      case 'cambiar-sede': return this.accionSimple(() => this.modelo.cambiarSede(id, siteId));
      case 'cambiar-modo': return this.cambiarModo(id, name, punchMode);
      case 'teletrabajo': return this.abrirTeletrabajo(empleado);
      case 'control-horario': return this.cambiarControlHorario(empleado);
      case 'guardar-ficha': return this.guardarFicha(empleado);
      default: return undefined;
    }
  }

  async restablecerPin(id, nombre) {
    if (!(await this.vista.confirmar(`¿Restablecer el PIN de ${nombre}? Su sesión en el celular se cerrará.`,
      'Restablecer PIN'))) return;
    try {
      const { temporaryPin } = await this.modelo.restablecerPin(id);
      this.vista.mostrarPin(`Nuevo PIN temporal de ${nombre}`, temporaryPin);
      this.cargarEmpleados();
    } catch (error) {
      this.errorEmpleados(error);
    }
  }

  /** Pide su último día: desde el siguiente ya no cuenta como ausente. */
  async darDeBaja({ id, name, employedSince }) {
    const hoy = hoyIso();
    const fecha = await this.vista.confirmarConFecha(
      `¿Dar de baja a ${name}? No podrá ingresar ni marcar; su historial se conserva.`, 'Dar de baja', true,
      { etiqueta: 'Último día de trabajo', valor: hoy, min: employedSince ?? '', max: hoy });
    if (!fecha) return;
    await this.accionSimple(() => this.modelo.darDeBaja(id, fecha), `Listo: ${name} quedó de baja.`);
  }

  /** Pide su primer día de vuelta: el tiempo que estuvo fuera no cuenta como ausencia. */
  async reactivar({ id, name, leftOn }) {
    const hoy = hoyIso();
    const fecha = await this.vista.confirmarConFecha(
      `¿Reactivar a ${name}? Vuelve a ingresar con su PIN de siempre. Si regresa al día siguiente de su baja, `
        + 'se toma como si nunca se hubiera ido.', 'Reactivar', false,
      { etiqueta: 'Primer día de vuelta', valor: hoy, min: leftOn ?? '', max: sumarDias(hoy, DIAS_ADELANTE_INGRESO) });
    if (!fecha) return;
    await this.accionSimple(() => this.modelo.reactivar(id, fecha), `Listo: ${name} está activo de nuevo.`);
  }

  async mostrarHistorialLaboral(id) {
    this.idHistorialLaboral = id;
    const corregir = this.puede('EMPLOYEE_WRITE');
    try {
      this.vista.mostrarHistorialLaboral(await this.modelo.historialLaboral(id), { corregir });
    } catch {
      this.vista.mostrarHistorialLaboral([], { corregir });   // la ficha igual muestra desde cuándo trabaja
    }
  }

  /**
   * Corrige un error al escribir el ingreso o la baja. Antes avisa desde qué día se recalculan las novedades:
   * desde la fecha más temprana que cambió (la vieja o la nueva).
   */
  async corregirPeriodo(periodo, { desde, hasta }) {
    const problema = problemaDeCorreccionPeriodo({ desde, hasta, abierto: !periodo.to }, hoyIso());
    if (problema) {
      this.vista.mostrarErrorEmpleados(problema);
      return;
    }
    const cambiadas = [];
    if (desde !== periodo.from) cambiadas.push(desde, periodo.from);
    if (periodo.to && hasta !== periodo.to) cambiadas.push(hasta, periodo.to);
    if (!cambiadas.length) {
      this.vista.mostrarErrorEmpleados('Las fechas son las mismas: no hay nada que corregir.');
      return;
    }
    const desdeCuando = cambiadas.sort()[0].split('-').reverse().join('/');
    const si = await this.vista.confirmar(`¿Corregir el período a ${periodoLaboral({ from: desde, to: hasta })}? `
      + `Las novedades de nómina desde el ${desdeCuando} se recalculan: si ya las exportaste, vuelve a exportarlas.`,
    'Corregir fechas');
    if (!si) return;
    const id = this.idHistorialLaboral;
    await this.accionSimple(() => this.modelo.corregirPeriodo(id, periodo.id, { desde, hasta }),
      'Listo: las fechas quedaron corregidas. El cambio está en el Historial.');
    await this.mostrarHistorialLaboral(id);
  }

  async liberarCelular(id, nombre) {
    if (!(await this.vista.confirmar(`¿Liberar el celular de ${nombre}? Su sesión en ese celular se cerrará `
      + 'y el próximo celular con el que ingrese quedará registrado.', 'Liberar celular'))) return;
    await this.accionSimple(() => this.modelo.liberarCelular(id), `Listo: el celular de ${nombre} quedó libre.`);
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
    if (!(await this.vista.confirmar('¿Quitar este período de teletrabajo? Si está en curso, desde ya marca en su sede. '
      + 'Las marcaciones ya hechas no cambian.', 'Quitar fechas'))) return;
    try {
      await this.modelo.quitarTeletrabajo(periodo.id);
      await this.abrirTeletrabajo(this.empleadoEnTeletrabajo);
      this.cargarEmpleados();
    } catch (error) {
      this.vista.mostrarErrorTeletrabajo(error.mensaje);
    }
  }

  // ---------- Corrección de marcaciones ----------
  async abrirCorrecciones(empleado) {
    this.empleadoEnCorreccion = empleado;
    const hoy = hoyIso();
    this.vista.prepararCorrecciones({ hoy });
    await this.cargarMarcasDelDia(hoy);
  }

  async cargarMarcasDelDia(dia) {
    this.diaEnCorreccion = dia;
    if (!dia) return;
    try {
      const marcas = await this.modelo.marcasDelDia(this.empleadoEnCorreccion.id, dia);
      this.vista.mostrarMarcasDelDia(this.empleadoEnCorreccion, marcas);
      this.vista.mostrarErrorCorrecciones(null);
    } catch (error) {
      this.errorCorrecciones(error);
    }
  }

  async agregarMarcaManual(datos) {
    const problema = problemaDeMarcaManual(datos, hoyIso());
    if (problema) {
      this.vista.mostrarErrorCorrecciones(problema);
      return;
    }
    try {
      await this.modelo.agregarMarcaManual(this.empleadoEnCorreccion.id, datos);
      this.vista.limpiarFormMarcaManual();
      this.vista.mostrarExito('Listo: marca agregada. Se ve como «Manual» y quedó en el Historial.');
      await this.cargarMarcasDelDia(datos.dia);
    } catch (error) {
      this.errorCorrecciones(error);
    }
  }

  /** Anular pide el motivo: la marca no se borra, queda tachada con él. */
  async anularMarca(marca) {
    const motivo = await this.vista.confirmarConOpcion(
      `¿Anular la ${marca.type === 'ENTRADA' ? 'entrada' : 'salida'} de las ${hora(marca.at)}? No se borra: queda `
        + 'tachada y deja de contar.', 'Anular marca', true,
      { etiqueta: 'Motivo', opciones: Object.entries(MOTIVOS_CORRECCION), valor: 'MARCO_POR_ERROR' });
    if (!motivo) return;
    try {
      await this.modelo.anularMarca(marca.id, { motivo });
      this.vista.mostrarExito('Listo: marca anulada. Quedó en el Historial.');
      await this.cargarMarcasDelDia(this.diaEnCorreccion);
    } catch (error) {
      this.errorCorrecciones(error);
    }
  }

  errorCorrecciones(error) {
    if (error.estado === 401) {
      this.prepararIngreso(error.mensaje);
      return;
    }
    this.vista.mostrarErrorCorrecciones(error.mensaje);
  }

  // ---------- Permisos (justificaciones) ----------
  async abrirPermisos(empleado) {
    this.empleadoEnPermisos = empleado;
    try {
      const permisos = await this.modelo.permisos(empleado.id);
      this.vista.mostrarPermisos(empleado, permisos, this.puede('LEAVE_MANAGE'));
    } catch (error) {
      this.errorPermisos(error);
    }
  }

  async registrarPermiso(datos) {
    const problema = problemaDePermiso(datos);
    if (problema) {
      this.vista.mostrarErrorPermisos(problema);
      return;
    }
    try {
      await this.modelo.registrarPermiso(this.empleadoEnPermisos.id, datos);
      this.vista.mostrarErrorPermisos(null);
      this.vista.limpiarFormPermiso();
      this.vista.mostrarExito('Listo: permiso registrado. Esos días no cuentan como ausencia.');
      await this.abrirPermisos(this.empleadoEnPermisos);
    } catch (error) {
      this.errorPermisos(error);
    }
  }

  async anularPermiso(permiso) {
    if (!(await this.vista.confirmar('¿Anular este permiso? Esos días vuelven a contar: si no marcó, quedará ausente. '
      + 'El permiso no se borra, queda como anulado.', 'Anular permiso', true))) return;
    try {
      await this.modelo.anularPermiso(permiso.id);
      await this.abrirPermisos(this.empleadoEnPermisos);
    } catch (error) {
      this.errorPermisos(error);
    }
  }

  errorPermisos(error) {
    if (error.estado === 401) {
      this.prepararIngreso(error.mensaje);
      return;
    }
    this.vista.mostrarErrorPermisos(error.mensaje);
  }

  /** El aviso antes de cambiar la forma de marcar: cierra sesiones, así que siempre se confirma. */
  confirmarModo(nombre, modo) {
    const aviso = modo === 'DESK'
      ? `¿${nombre} marcará desde su computadora? Su celular quedará registrado la próxima vez que ingrese.`
      : `¿${nombre} marcará con la tablet de la entrada? Su sesión en la computadora se cerrará.`;
    return this.vista.confirmar(aviso, 'Cambiar');
  }

  async cambiarModo(id, nombre, modo) {
    if (!(await this.confirmarModo(nombre, modo))) {
      this.cargarEmpleados();   // devuelve el selector a su valor
      return;
    }
    await this.accionSimple(() => this.modelo.cambiarModo(id, modo), `Listo: ${nombre} cambió su forma de marcar.`);
  }

  /** Ficha del empleado: guarda la sede y la forma de marcar que cambiaron, con un solo botón. */
  async guardarFicha({ id, name, siteId, punchMode, cambios = {} }) {
    if (!cambios.sede && !cambios.modo) return;
    if (cambios.modo && !(await this.confirmarModo(name, punchMode))) return;
    try {
      if (cambios.modo) await this.modelo.cambiarModo(id, punchMode);
      if (cambios.sede) await this.modelo.cambiarSede(id, siteId);
      this.vista.mostrarExito(`Listo: se guardaron los cambios de ${name}.`);
      this.cargarEmpleados();
    } catch (error) {
      this.errorEmpleados(error);
      this.cargarEmpleados();   // la ficha vuelve a lo que guarda el servidor
    }
  }

  /** exito: el «Listo» que se muestra si salió bien (opcional). */
  async accionSimple(llamada, exito = null) {
    try {
      await llamada();
      if (exito) this.vista.mostrarExito(exito);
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
      const [administradoras, empleados] = await Promise.all([this.modelo.administradoras(),
        this.puede('EMPLOYEE_READ') ? this.modelo.empleados().catch(() => []) : []]);
      this.vista.pintarAdministradoras(administradoras, this.perfil.correo, empleados.filter((e) => e.active));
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

  /** accion: 'rol' (valor = rol nuevo) | 'empleado' (valor = id del empleado o null) | 'enlace' | 'baja' */
  async accionAdministradora(accion, { id, name }, valor) {
    try {
      if (accion === 'rol') {
        if (!(await this.vista.confirmar(`¿Cambiar lo que puede hacer ${name} a «${ROLES[valor]}»?`, 'Cambiar'))) {
          this.cargarAdministradoras();   // devuelve el selector a su valor
          return;
        }
        await this.modelo.cambiarRol(id, valor);
      } else if (accion === 'empleado') {
        await this.modelo.vincularEmpleado(id, valor);
        this.vista.mostrarExito(valor
          ? `Listo: ${name} no podrá corregir sus propias marcaciones mientras haya otra persona con rol de administración.`
          : `Listo: ${name} ya no está vinculada a un empleado.`);
      } else if (accion === 'enlace') {
        const { link } = await this.modelo.nuevoEnlace(id);
        this.vista.mostrarEnlace(`Nuevo enlace de acceso de ${name}`, link);
      } else if (accion === 'baja') {
        if (!(await this.vista.confirmar(`¿Quitar el acceso de ${name}? Se cerrarán sus sesiones.`, 'Quitar acceso', true))) return;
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
    await this.cargarFeriados();   // aparte: si fallan, el resto de la configuración igual se ve
    await this.cargarAviso();
  }

  // ---------- Aviso de privacidad ----------
  async cargarAviso() {
    try {
      this.aviso = await this.modelo.aviso();
      this.vista.mostrarAviso(this.aviso);
      this.vista.mostrarErrorAviso(null);
    } catch (error) {
      this.errorAviso(error);
    }
  }

  /** Cómo lo leería el empleado: lo arma el servidor, con el mismo relleno que usa la app. */
  async verPreviaAviso(borrador) {
    const problema = problemaDeAviso(borrador);
    if (problema) {
      this.vista.mostrarErrorAviso(problema);
      return;
    }
    try {
      const { text } = await this.modelo.vistaPreviaAviso({ ...borrador, version: this.aviso?.version });
      this.vista.mostrarVistaPreviaAviso(text);
      this.vista.mostrarErrorAviso(null);
    } catch (error) {
      this.errorAviso(error);
    }
  }

  async publicarAviso(borrador) {
    this.vista.mostrarExito(null);
    const problema = problemaDeAviso(borrador);
    if (problema) {
      this.vista.mostrarErrorAviso(problema);
      return;
    }
    if (!(await this.vista.confirmar(confirmacionAviso(borrador.dias, this.aviso?.retentionDays), 'Publicar'))) return;
    try {
      this.aviso = await this.modelo.publicarAviso({ ...borrador, version: this.aviso?.version });
      this.vista.mostrarAviso(this.aviso);
      this.vista.mostrarErrorAviso(null);
      this.vista.mostrarExito(`Listo: se publicó la versión ${this.aviso.number}. Quedó en el Historial.`);
    } catch (error) {
      this.errorAviso(error);
      if (error.motivo === 'AVISO_CAMBIO') {
        // Otra administradora publicó antes: se muestra la suya (el mensaje del servidor lo explica)
        this.aviso = await this.modelo.aviso().catch(() => this.aviso);
        this.vista.mostrarAviso(this.aviso);
      }
    }
  }

  errorAviso(error) {
    if (error.estado === 401) {
      this.prepararIngreso(error.mensaje);
      return;
    }
    this.vista.mostrarErrorAviso(error.mensaje);
  }

  /** En la ficha. Si no se puede saber, el bloque simplemente no aparece. */
  async mostrarAcuseAviso(id) {
    let texto = null;
    try {
      texto = textoAcuseAviso(await this.modelo.avisoDeEmpleado(id), fechaCorta);
    } catch {
      // sin dato, sin bloque
    }
    if (this.vista.empleadoFicha?.id === id) this.vista.mostrarAcuseAviso(texto);   // si ya abrió otra ficha, nada
  }

  // ---------- Feriados ----------
  async cargarFeriados() {
    this.anioFeriados ??= Number(hoyIso().slice(0, 4));
    try {
      const anio = await this.modelo.feriados(this.anioFeriados);
      this.vista.pintarFeriados(anio, { editable: this.puede('COMPANY_SETTINGS') });
      this.vista.mostrarErrorFeriados(null);
    } catch (error) {
      this.errorFeriados(error);
    }
  }

  async cambiarAnioFeriados(delta) {
    this.anioFeriados = (this.anioFeriados ?? Number(hoyIso().slice(0, 4))) + delta;
    this.vista.editarFeriado(null);
    await this.cargarFeriados();
  }

  async importarFeriados() {
    try {
      const { added, skipped } = await this.modelo.importarFeriados(this.anioFeriados);
      this.vista.mostrarExito(added
        ? `Listo: se agregaron ${added} feriados nacionales${skipped ? ` (${skipped} ya estaban)` : ''}.`
        : 'Ya tenías todos los feriados nacionales de este año.');
      await this.cargarFeriados();
    } catch (error) {
      this.errorFeriados(error);
    }
  }

  async guardarFeriado(datos) {
    const problema = problemaDeFeriado(datos);
    if (problema) {
      this.vista.mostrarErrorFeriados(problema);
      return;
    }
    try {
      await this.modelo.guardarFeriado({ ...datos, nombre: datos.nombre.trim() });
      this.vista.mostrarExito(datos.id
        ? 'Listo: feriado cambiado. Las ausencias de esos días se recalculan solas.'
        : 'Listo: feriado agregado. Ese día nadie queda ausente.');
      this.vista.editarFeriado(null);
      this.anioFeriados = Number(datos.fecha.slice(0, 4));   // muestra el año donde quedó
      await this.cargarFeriados();
    } catch (error) {
      this.errorFeriados(error);
    }
  }

  async quitarFeriado({ id, name }) {
    if (!(await this.vista.confirmar(`¿Quitar «${name}»? Ese día vuelve a ser laborable si el horario lo dice, `
      + 'y quien no marcó quedará ausente.', 'Quitar feriado', true))) return;
    try {
      await this.modelo.quitarFeriado(id);
      this.vista.mostrarExito('Listo: feriado quitado.');
      await this.cargarFeriados();
    } catch (error) {
      this.errorFeriados(error);
    }
  }

  errorFeriados(error) {
    if (error.estado === 401) {
      this.prepararIngreso(error.mensaje);
      return;
    }
    this.vista.mostrarErrorFeriados(error.mensaje);
  }

  /** datos: { modo }. El modo escritorio usa la ubicación de la sede principal. */
  async guardarModo({ modo }) {
    this.vista.mostrarExitoConfiguracion(null);
    try {
      if (modo === 'DESK') {
        const principal = (this.sedes ?? []).find((s) => s.main);
        if (principal?.latitude == null) {
          this.vista.mostrarErrorConfiguracion(
            'Primero ubica la sede principal en el mapa que aparece debajo de «Desde su computadora».');
          this.vista.pedirUbicacionPrincipal();
          return;
        }
        this.ajustes = await this.modelo.activarEscritorio(
          { latitud: principal.latitude, longitud: principal.longitude, radio: principal.radiusM });
        this.modo = 'DESK';
        this.vista.mostrarConfiguracion(this.ajustes);
        this.vista.mostrarExitoConfiguracion('Listo: los empleados nuevos marcarán desde su computadora. A los demás puedes cambiarlos en Empleados.');
      } else if (this.ajustes?.punchMode === 'DESK') {
        if (!(await this.vista.confirmar('¿Los empleados nuevos marcarán con la tablet de la entrada? '
          + 'Los actuales siguen como están.', 'Cambiar'))) return;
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

  /**
   * datos: { id, nombre, conUbicacion, latitud, longitud, radio } del editor y su mapa.
   * luegoEscritorio: se ubicó la sede principal desde «Desde su computadora»: al guardarla se activa ese modo.
   */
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
      if (datos.luegoEscritorio) {
        await this.guardarModo({ modo: 'DESK' });
        return;
      }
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
      && !(await this.vista.confirmar(`¿Desactivar «${sede.name}»? Dejará de contar al ubicar las marcaciones; su historial se conserva.`,
        'Desactivar', true))) {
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
    if (!(await this.vista.confirmar('¿Cancelar este horario programado? Seguirá rigiendo el actual.', 'Cancelar horario'))) return;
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
    if (!(await this.vista.confirmar(pregunta, controlado ? 'Quitar control' : 'Volver a controlar'))) return;
    return this.accionSimple(() => this.modelo.cambiarControlHorario(id, !controlado),
      controlado ? `Listo: ${name} ya no tiene control de horario.` : `Listo: ${name} vuelve a tener control de horario.`);
  }

  // ---------- Historial de cambios ----------
  /** Las acciones siempre; los empleados, si su rol los puede ver (si no, el filtro queda en «Todos»). */
  async prepararFiltrosHistorial() {
    let empleados = [];
    if (this.puede('EMPLOYEE_READ')) {
      try {
        empleados = await this.modelo.empleados();
      } catch {
        empleados = [];   // sin la lista igual se puede filtrar por acción y fechas
      }
    }
    this.vista.llenarFiltrosHistorial({ acciones: Object.entries(ACCIONES), empleados });
  }

  /** Valida el rango como el servidor y vuelve a la primera página con el filtro nuevo. */
  async filtrarHistorial(filtro) {
    const problema = problemaDeFiltroHistorial(filtro);
    if (problema) {
      this.vista.mostrarErrorHistorial(problema);
      return;
    }
    this.filtroHistorial = filtro;
    await this.cargarHistorial();
  }

  /** masAntiguos: «Ver más» trae la página siguiente y la suma al final. */
  async cargarHistorial({ masAntiguos = false } = {}) {
    this.paginaHistorial = masAntiguos ? (this.paginaHistorial ?? 0) + 1 : 0;
    try {
      const entradas = await this.modelo.historial(this.paginaHistorial, this.filtroHistorial);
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
