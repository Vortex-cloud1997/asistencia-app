import { aviso, crear, mostrarSolo, porId } from '../shared/dom.js';
import { fechaCorta, fechaLarga, hora, sumarDias } from '../shared/tiempo.js';
import { DIAS, diaDeFeriado, duracion, MOTIVOS_CORRECCION, periodoLaboral, TIPOS_PERMISO, urlFoto } from './model.js';
import { horasYMinutos } from './reporte.js';

const VISTAS = ['cargando', 'ingreso', 'panel'];
/** Formularios de Configuración que avisan antes de salir con cambios sin guardar. */
const FORMULARIOS_CON_CAMBIOS = ['form-reglas', 'form-horario', 'form-privacidad'];
const PARTES = ['modo', 'sedes', 'horario', 'reglas', 'feriados', 'privacidad'];
const TOAST_MS = 4500;

const MODOS = { TABLET: 'Tablet de la entrada', DESK: 'Su computadora' };
const NOMBRE_FILTRO = { SIN_MARCAR: 'sin marcar', ATRASO: 'atrasos', A_TIEMPO: 'a tiempo', PRESENTES: 'marcaron entrada', SALIERON: 'ya salieron',
  FUERA: 'fuera de zona' };

/** Vista del panel: DOM, diálogos y descargas. No decide nada ni llama a la API. */
export class PanelView {
  /** Miniaturas ya descargadas: se reutilizan en cada refresco y se olvidan al salir. */
  miniaturas = new Map();
  manejadorAccion = () => {};
  manejadorAccionAdministradora = () => {};
  manejadorAccionSede = () => {};
  manejadorQuitarTeletrabajo = () => {};
  manejadorCancelarHorario = () => {};
  /** La sede que se está editando (null = sede nueva) y si el editor está bajo «Desde su computadora». */
  sedeEditada = null;
  editorEnOficina = false;
  /** Sedes que pintó el presentador (para saber si la principal ya está ubicada). */
  sedes = [];
  /** Lo que el rol permite con los empleados y el empleado abierto en la ficha. */
  permitidas = {};
  empleadoFicha = null;
  /** Mapa de Leaflet (se crea la primera vez que se muestra) y la ubicación elegida en él. */
  mapa = null;
  marcador = null;
  circulo = null;
  punto = null;   // { lat, lng } o null mientras no elija
  temporizadorToast = null;
  manejadorDescartarConfiguracion = () => {};

  constructor() {
    // Interacciones solo visuales: no pasan por el presentador
    porId('cerrar-pin').addEventListener('click', () => this.ocultarPin());
    porId('cerrar-enlace').addEventListener('click', () => this.ocultarEnlace());
    porId('sede-con-ubicacion').addEventListener('change',
      () => this.#mostrarBloqueEscritorio(porId('sede-con-ubicacion').checked));
    porId('cancelar-sede').addEventListener('click', () => this.cerrarEditorSede());
    porId('radio').addEventListener('input', () => this.#pintarPunto());
    porId('mi-ubicacion').addEventListener('click', () => this.#usarMiUbicacion());
    porId('usar-coordenadas').addEventListener('click', () => this.#usarCoordenadas());
    porId('coordenadas-pegadas').addEventListener('keydown', (evento) => {
      if (evento.key === 'Enter') {
        evento.preventDefault();
        this.#usarCoordenadas();
      }
    });
    porId('cerrar-fotos').addEventListener('click', () => porId('dialogo-fotos').close());
    // Teletrabajo: «Hasta» parte de «Desde» (lo común es un solo día o pocos seguidos)
    porId('teletrabajo-desde').addEventListener('change', () => {
      const desde = porId('teletrabajo-desde').value;
      const hasta = porId('teletrabajo-hasta');
      if (desde && (!hasta.value || hasta.value < desde)) hasta.value = desde;
      hasta.min = desde || hasta.min;
    });

    // Formularios de alta: se abren con su botón, la lista va primero
    this.#desplegable('abrir-alta-empleado', 'form-empleado', 'cancelar-alta', 'nuevo-codigo');
    this.#desplegable('abrir-alta-administradora', 'form-administradora', 'cancelar-alta-administradora',
      'nueva-admin-nombre');

    // Configuración: una parte a la vez
    for (const boton of document.querySelectorAll('.subpestana')) {
      boton.addEventListener('click', async () => {
        if (await this.#puedeDejarCambios()) this.#mostrarParte(boton.dataset.parte);
      });
    }
    // Elegir «Desde su computadora» despliega aquí mismo la ubicación de la oficina principal
    for (const opcion of document.querySelectorAll('input[name="modo"]')) {
      opcion.addEventListener('change', () => {
        this.#actualizarRequisito({ abrir: true });
        this.#actualizarGuardarModo();
      });
    }
    // Reglas, horario y aviso recuerdan si tienen cambios sin guardar
    for (const id of FORMULARIOS_CON_CAMBIOS) {
      const form = porId(id);
      const ensuciar = () => { form.dataset.sucio = '1'; };
      form.addEventListener('input', ensuciar);
      form.addEventListener('change', ensuciar);
    }
    window.addEventListener('beforeunload', (evento) => {
      if (this.#formularioSucio() || this.#hayCambiosFicha()) evento.preventDefault();
    });
    porId('cambiar-ubicacion-oficina').addEventListener('click', () => this.#abrirEditorOficina());

    // Ficha del empleado
    porId('cerrar-ficha').addEventListener('click', () => this.#cerrarFicha());
    porId('ficha-empleado').addEventListener('cancel', (evento) => {   // Esc
      evento.preventDefault();
      this.#cerrarFicha();
    });
    porId('ficha-empleado').addEventListener('close', () => { this.empleadoFicha = null; });
    // Un clic en el fondo oscuro cierra, como en cualquier panel lateral (pasa por «¿Descartar los cambios?»)
    cerrarAlTocarFuera(porId('ficha-empleado'), () => this.#cerrarFicha());
    for (const boton of document.querySelectorAll('[data-copiar]')) {
      boton.addEventListener('click', () => copiar(porId(boton.dataset.copiar).textContent.trim(), boton));
    }
    for (const caja of document.querySelectorAll('.tabla-caja')) vigilarDesborde(caja);
    cerrarAlTocarFuera(porId('dialogo-fotos'), () => porId('dialogo-fotos').close());
    // Pestañas de la ficha (Resumen · Marcaciones · Permisos · Acceso), con flechas del teclado
    for (const pestana of document.querySelectorAll('.ficha__pestana')) {
      pestana.addEventListener('click', () => this.#mostrarPestanaFicha(pestana.dataset.pestana));
    }
    porId('ficha-empleado').querySelector('.ficha__pestanas')
      .addEventListener('keydown', (evento) => moverEntrePestanas(evento, '.ficha__pestana'));
    // Los formularios de «agregar» de la ficha se abren con su botón
    for (const form of porId('ficha-empleado').querySelectorAll('form:has(.plegable__abrir)')) {
      const abrir = form.querySelector('.plegable__abrir');
      abrir.addEventListener('click', () => {
        abrir.hidden = true;
        abrir.setAttribute('aria-expanded', 'true');
        const cuerpo = form.querySelector('.plegable__cuerpo');
        cuerpo.hidden = false;
        cuerpo.querySelector('input, select')?.focus();
      });
      form.querySelector('.plegable__cerrar').addEventListener('click', () => {
        plegar(form);
        abrir.focus();
      });
    }
    for (const id of ['ficha-sede', 'ficha-modo']) {
      porId(id).addEventListener('change', () => this.#revisarCambiosFicha());
    }
    const enFicha = (id, accion) => porId(id).addEventListener('click',
      () => this.empleadoFicha && this.manejadorAccion(accion, this.empleadoFicha));
    enFicha('ficha-control-horario', 'control-horario');
    enFicha('ficha-restablecer-pin', 'restablecer-pin');
    enFicha('ficha-liberar-celular', 'liberar-celular');
    enFicha('ficha-baja', 'dar-de-baja');
    enFicha('ficha-reactivar', 'reactivar');
    porId('form-ficha').addEventListener('submit', (evento) => {
      evento.preventDefault();
      const e = this.empleadoFicha;
      if (!e) return;
      const siteId = Number(porId('ficha-sede').value);
      const punchMode = porId('ficha-modo').value;
      this.manejadorAccion('guardar-ficha', { ...e, siteId: porId('ficha-campo-sede').hidden ? e.siteId : siteId,
        punchMode: porId('ficha-campo-modo').hidden ? e.punchMode : punchMode, cambios: this.#cambiosFicha() });
    });

    // Pestañas con flechas del teclado (patrón de pestañas WAI-ARIA)
    porId('vista-panel').querySelector('.pestanas').addEventListener('keydown', (evento) => this.#moverPestana(evento));
  }

  // ---------- Eventos ----------
  alIngresar(manejador) {
    porId('form-ingreso').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador(porId('correo').value, porId('contrasena').value);
    });
  }

  alSalir(manejador) {
    porId('salir').addEventListener('click', () => manejador());
  }

  alCambiarSeccion(manejador) {
    for (const pestana of document.querySelectorAll('.pestana')) {
      pestana.addEventListener('click', async () => {
        if (pestana.getAttribute('aria-selected') === 'true') return;
        if (await this.#puedeDejarCambios()) manejador(pestana.dataset.seccion);
      });
    }
  }

  alCambiarFecha(manejador) {
    porId('fecha').addEventListener('change', () => manejador());
  }

  /** dias: -1 o +1. */
  alCambiarDia(manejador) {
    porId('dia-anterior').addEventListener('click', () => manejador(-1));
    porId('dia-siguiente').addEventListener('click', () => manejador(1));
  }

  alIrAHoy(manejador) {
    porId('ir-a-hoy').addEventListener('click', () => manejador());
  }

  /** cambio: { estado } al tocar un indicador o { texto } al buscar. */
  alFiltrarAsistencia(manejador) {
    for (const indicador of document.querySelectorAll('.indicador[data-filtro]')) {
      indicador.addEventListener('click', () => manejador({ estado: indicador.dataset.filtro }));
    }
    porId('buscar-asistencia').addEventListener('input', () => manejador({ texto: porId('buscar-asistencia').value }));
    const verTodos = () => {
      porId('buscar-asistencia').value = '';
      manejador({ texto: '', estado: null });
    };
    porId('quitar-filtro').addEventListener('click', verTodos);
    porId('vacio-quitar-filtros').addEventListener('click', verTodos);
  }

  alBuscarEmpleado(manejador) {
    porId('buscar-empleado').addEventListener('input', () => manejador(porId('buscar-empleado').value));
  }

  alExportar(manejador) {
    porId('exportar').addEventListener('click', () => manejador());
  }

  /** vista: 'DIA' | 'PERIODO'. */
  alCambiarVistaAsistencia(manejador) {
    for (const boton of document.querySelectorAll('.segmento[data-vista]')) {
      boton.addEventListener('click', () => {
        if (boton.getAttribute('aria-pressed') !== 'true') manejador(boton.dataset.vista);
      });
    }
  }

  /** { predefinido } con un atajo, o { desde, hasta } al cambiar una fecha. */
  alElegirPeriodo(manejador) {
    for (const atajo of document.querySelectorAll('[data-predefinido]')) {
      atajo.addEventListener('click', () => manejador({ predefinido: atajo.dataset.predefinido }));
    }
    for (const id of ['periodo-desde', 'periodo-hasta']) {
      porId(id).addEventListener('change', () =>
        manejador({ desde: porId('periodo-desde').value, hasta: porId('periodo-hasta').value }));
    }
  }

  alExportarPeriodo(manejador) {
    porId('exportar-periodo').addEventListener('click', () => manejador());
  }

  /** { predefinido } con un atajo, o { desde, hasta, empleadoId, sedeId } al cambiar un filtro. */
  alFiltrarMarcas(manejador) {
    for (const atajo of document.querySelectorAll('[data-rango-marcas]')) {
      atajo.addEventListener('click', () => manejador({ predefinido: atajo.dataset.rangoMarcas }));
    }
    for (const id of ['marcas-desde', 'marcas-hasta', 'marcas-empleado', 'marcas-sede']) {
      porId(id).addEventListener('change', () => manejador({
        desde: porId('marcas-desde').value, hasta: porId('marcas-hasta').value,
        empleadoId: porId('marcas-empleado').value || null, sedeId: porId('marcas-sede').value || null,
      }));
    }
  }

  alExportarMarcas(manejador) {
    porId('exportar-marcas').addEventListener('click', () => manejador());
  }

  alDarDeAlta(manejador) {
    porId('form-empleado').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador({
        codigo: porId('nuevo-codigo').value,
        nombre: porId('nuevo-nombre').value,
        cargo: porId('nuevo-cargo').value,
        sede: porId('campo-sede-empleado').hidden ? null : Number(porId('nueva-sede').value),
        modo: porId('nuevo-modo').value,
        ingreso: porId('nuevo-ingreso').value,
      });
    });
  }

  /** accion: 'restablecer-pin' | 'dar-de-baja' | 'reactivar' | 'teletrabajo' | 'guardar-ficha' | … */
  alAccionEmpleado(manejador) {
    this.manejadorAccion = manejador;
  }

  alCrearAdministradora(manejador) {
    porId('form-administradora').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador({
        nombre: porId('nueva-admin-nombre').value,
        correo: porId('nueva-admin-correo').value,
        rol: porId('nueva-admin-rol').value,
      });
    });
  }

  /** accion: 'rol' (con el rol elegido) | 'enlace' | 'baja' */
  alAccionAdministradora(manejador) {
    this.manejadorAccionAdministradora = manejador;
  }

  /** Al guardar: el modo elegido. La ubicación es de cada sede. */
  alGuardarModo(manejador) {
    porId('form-modo').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador({ modo: document.querySelector('input[name="modo"]:checked')?.value ?? 'TABLET' });
    });
  }

  /** Las fechas elegidas en el diálogo de teletrabajo. */
  alAgregarTeletrabajo(manejador) {
    porId('form-teletrabajo').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador({ desde: porId('teletrabajo-desde').value, hasta: porId('teletrabajo-hasta').value });
    });
  }

  alQuitarTeletrabajo(manejador) {
    this.manejadorQuitarTeletrabajo = manejador;
  }

  /** cambiarDia(dia) · agregar({ dia, hora, tipo, motivo, nota }) · anular(marca) */
  alCorrecciones({ cambiarDia, agregar, anular }) {
    porId('manual-motivo').replaceChildren(opcion('', 'Elige…'),
      ...Object.entries(MOTIVOS_CORRECCION).map(([valor, texto]) => opcion(valor, texto)));
    porId('correccion-dia').addEventListener('change', () => {
      this.#limitarFlechasCorreccion();
      cambiarDia(porId('correccion-dia').value);
    });
    for (const [id, dias] of [['correccion-anterior', -1], ['correccion-siguiente', 1]]) {
      porId(id).addEventListener('click', () => {
        const dia = porId('correccion-dia');
        const nuevo = sumarDias(dia.value, dias);
        if (!dia.value || (dia.min && nuevo < dia.min) || (dia.max && nuevo > dia.max)) return;
        dia.value = nuevo;
        dia.dispatchEvent(new Event('change'));
      });
    }
    porId('form-marca-manual').addEventListener('submit', (evento) => {
      evento.preventDefault();
      agregar({ dia: porId('correccion-dia').value, hora: porId('manual-hora').value, tipo: porId('manual-tipo').value,
        motivo: porId('manual-motivo').value, nota: porId('manual-nota').value });
    });
    this.manejadorAnularMarca = anular;
  }

  /** El día propuesto (hoy) y los límites: del primero del mes hasta hoy. */
  prepararCorrecciones({ hoy }) {
    const dia = porId('correccion-dia');
    dia.value = hoy;
    dia.max = hoy;
    dia.min = `${hoy.slice(0, 8)}01`;
    this.#limitarFlechasCorreccion();
  }

  #limitarFlechasCorreccion() {
    const dia = porId('correccion-dia');
    porId('correccion-anterior').disabled = !dia.value || dia.value <= dia.min;
    porId('correccion-siguiente').disabled = !dia.value || dia.value >= dia.max;
  }

  /** Cada marca con su hora y origen; las anuladas, tachadas; las manuales, con su motivo. */
  mostrarMarcasDelDia(empleado, marcas) {
    if (this.empleadoFicha?.id !== empleado.id) return;
    porId('marcas-del-dia').replaceChildren(...marcas.map((m) => {
      const li = crear('li', 'periodos__fila');
      const texto = crear('span', null, `${m.type === 'ENTRADA' ? 'Entrada' : 'Salida'} ${hora(m.at)}`);
      li.append(texto);
      if (m.origin === 'MANUAL') li.append(crear('span', 'chip chip--neutro', 'Manual'));
      if (m.selfCorrection) li.append(crear('span', 'chip chip--ambar', 'Autocorrección'));
      if (m.reason) texto.title = MOTIVOS_CORRECCION[m.reason] ?? m.reason;
      if (m.annulled) {
        texto.classList.add('tachado');
        li.append(crear('span', 'chip', 'Anulada'));
      } else {
        const anular = crear('button', 'boton boton--secundario boton--compacto', 'Anular');
        anular.type = 'button';
        anular.addEventListener('click', () => this.manejadorAnularMarca(m));
        li.append(anular);
      }
      return li;
    }));
    porId('sin-marcas-del-dia').hidden = marcas.length > 0;
  }

  mostrarErrorCorrecciones(mensaje) {
    aviso(porId('error-correcciones'), mensaje);
  }

  limpiarFormMarcaManual() {
    plegar(porId('form-marca-manual'));
    porId('manual-hora').value = '';
    porId('manual-motivo').value = '';
    porId('manual-nota').value = '';
  }

  /** registrar({ tipo, desde, hasta, nota }) · anular(permiso) */
  alPermisos({ registrar, anular }) {
    porId('permiso-tipo').replaceChildren(...Object.entries(TIPOS_PERMISO).map(([valor, texto]) => opcion(valor, texto)));
    porId('form-permiso').addEventListener('submit', (evento) => {
      evento.preventDefault();
      registrar({ tipo: porId('permiso-tipo').value, desde: porId('permiso-desde').value,
        hasta: porId('permiso-hasta').value, nota: porId('permiso-nota').value });
    });
    this.manejadorAnularPermiso = anular;
  }

  /** Los valores del formulario de reglas, como números (NaN si el campo está vacío). */
  alGuardarReglas(manejador) {
    porId('form-reglas').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador({
        intervalo: Number.parseInt(porId('regla-intervalo').value, 10),
        jornada: Number.parseInt(porId('regla-jornada').value, 10),
        fueraDeZona: porId('regla-fuera-de-zona').value,
        validarRed: porId('regla-validar-red').checked,
      });
    });
  }

  /** Lo que se eligió en el formulario del horario: solo los días que se trabajan. */
  alGuardarHorario(manejador) {
    porId('form-horario').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador({
        desde: porId('horario-desde').value,
        tolerancia: Number.parseInt(porId('horario-tolerancia').value, 10),
        dias: DIAS.filter(([dia]) => porId(`trabaja-${dia}`).checked).map(([dia]) => ({
          dia, entrada: porId(`entrada-${dia}`).value, salida: porId(`salida-${dia}`).value,
        })),
      });
    });
  }

  alCancelarHorario(manejador) {
    this.manejadorCancelarHorario = manejador;
  }

  alVerMasHistorial(manejador) {
    porId('ver-mas-historial').addEventListener('click', () => manejador());
  }

  /** manejador({ accion, empleadoId, desde, hasta }): los vacíos llegan como ''. */
  alFiltrarHistorial(manejador) {
    porId('filtros-historial').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador(this.#filtroHistorial());
    });
    // Como en Novedades y Marcaciones: se filtra al cambiar, sin botón «Filtrar»
    for (const id of ['historial-accion', 'historial-empleado', 'historial-desde', 'historial-hasta']) {
      porId(id).addEventListener('change', () => manejador(this.#filtroHistorial()));
    }
    porId('limpiar-historial').addEventListener('click', () => {
      porId('filtros-historial').reset();
      manejador(this.#filtroHistorial());
    });
  }

  #filtroHistorial() {
    const filtro = {
      accion: porId('historial-accion').value,
      empleadoId: porId('historial-empleado').value,
      desde: porId('historial-desde').value,
      hasta: porId('historial-hasta').value,
    };
    porId('limpiar-historial').hidden = !Object.values(filtro).some(Boolean);
    return filtro;
  }

  /** acciones: [[codigo, texto]] · empleados: [{ id, code, name }]. Conserva lo que estaba elegido. */
  llenarFiltrosHistorial({ acciones, empleados }) {
    llenarOpciones(porId('historial-accion'), 'Todas', acciones.map(([valor, texto]) => [valor, texto]));
    llenarOpciones(porId('historial-empleado'), 'Todos',
      empleados.map(({ id, code, name }) => [String(id), `${name} (${code})`]));
  }

  alAgregarSede(manejador) {
    porId('agregar-sede').addEventListener('click', () => manejador());
  }

  /** accion: 'editar' | 'desactivar' | 'reactivar' */
  alAccionSede(manejador) {
    this.manejadorAccionSede = manejador;
  }

  /**
   * Al guardar la sede: el nombre, si tiene ubicación, el punto del mapa y el radio.
   * luegoEscritorio: se está ubicando la sede principal desde «Desde su computadora».
   */
  alGuardarSede(manejador) {
    porId('form-sede').addEventListener('submit', (evento) => {
      evento.preventDefault();
      manejador({
        id: this.sedeEditada?.id ?? null,
        nombre: porId('nombre-sede').value,
        conUbicacion: porId('sede-con-ubicacion').checked,
        latitud: this.punto?.lat ?? null,
        longitud: this.punto?.lng ?? null,
        radio: Number(porId('radio').value),
        luegoEscritorio: this.editorEnOficina && this.modoGuardado !== 'DESK',
      });
    });
  }

  /**
   * Confirmación propia (no el confirm() del navegador). Devuelve una promesa con true o false.
   * mensaje: «¿Pregunta? Detalle.»; accion: el verbo del botón; peligro: botón rojo para lo que no se deshace fácil.
   */
  confirmar(mensaje, accion = 'Confirmar', peligro = false) {
    this.#sinCamposExtra();
    return this.#preguntar(mensaje, accion, peligro);
  }

  /** Como confirmar, pero pide elegir una opción. Devuelve la elegida o null si se canceló. opciones: [[valor, texto]] */
  async confirmarConOpcion(mensaje, accion, peligro, { etiqueta, opciones, valor = '' }) {
    this.#sinCamposExtra();
    const selector = porId('confirmar-opcion');
    porId('confirmar-etiqueta-opcion').textContent = etiqueta;
    selector.replaceChildren(opcion('', 'Elige…'), ...opciones.map(([v, t]) => opcion(v, t)));
    selector.value = valor;
    selector.required = true;
    porId('confirmar-campo-opcion').hidden = false;
    const si = await this.#preguntar(mensaje, accion, peligro);
    return si && selector.value ? selector.value : null;
  }

  #sinCamposExtra() {
    porId('confirmar-campo-fecha').hidden = true;
    porId('confirmar-fecha').required = false;
    porId('confirmar-campo-opcion').hidden = true;
    porId('confirmar-opcion').required = false;
  }

  /**
   * Como confirmar, pero pide también una fecha. Devuelve la fecha elegida (AAAA-MM-DD) o null si se canceló.
   * fecha: { etiqueta, valor, min, max }.
   */
  async confirmarConFecha(mensaje, accion, peligro, { etiqueta, valor, min = '', max = '' }) {
    this.#sinCamposExtra();
    const campo = porId('confirmar-fecha');
    porId('confirmar-etiqueta-fecha').textContent = etiqueta;
    campo.value = valor;
    campo.min = min ?? '';
    campo.max = max ?? '';
    campo.required = true;
    porId('confirmar-campo-fecha').hidden = false;
    const si = await this.#preguntar(mensaje, accion, peligro);
    return si && campo.value ? campo.value : null;
  }

  #preguntar(mensaje, accion, peligro) {
    const corte = mensaje.indexOf('?');
    porId('confirmar-pregunta').textContent = corte === -1 ? mensaje : mensaje.slice(0, corte + 1);
    const detalle = corte === -1 ? '' : mensaje.slice(corte + 1).trim();
    porId('confirmar-detalle').textContent = detalle;
    porId('confirmar-detalle').hidden = !detalle;
    const si = porId('confirmar-si');
    si.textContent = accion;
    si.className = `boton ${peligro ? 'boton--peligro' : 'boton--primario'}`;
    const dialogo = porId('dialogo-confirmar');
    dialogo.returnValue = '';
    return new Promise((resolver) => {
      dialogo.addEventListener('close', () => resolver(dialogo.returnValue === 'si'), { once: true });
      dialogo.showModal();
    });
  }

  /** «Listo: …» flotante y siempre a la vista; se va solo. */
  mostrarExito(mensaje) {
    if (!mensaje) return;
    porId('toast-texto').textContent = mensaje;
    const toast = porId('toast');
    const conPopover = typeof toast.showPopover === 'function';
    // Se vuelve a abrir para que quede encima del último diálogo (la capa superior apila en orden)
    if (conPopover) {
      if (toast.matches(':popover-open')) toast.hidePopover();
      toast.showPopover();
    } else {
      toast.classList.add('toast--visible');
    }
    clearTimeout(this.temporizadorToast);
    this.temporizadorToast = setTimeout(() => {
      if (conPopover && toast.matches(':popover-open')) toast.hidePopover();
      toast.classList.remove('toast--visible');
    }, TOAST_MS);
  }

  // ---------- Sesión ----------
  mostrarSubtitulo(texto) {
    porId('subtitulo').textContent = texto;
    porId('subtitulo').hidden = !texto;
  }

  mostrarIngreso(mensaje) {
    aviso(porId('error-ingreso'), mensaje);
    mostrarSolo(VISTAS, 'ingreso');
    document.title = 'Panel de asistencia · MarcaQR';
    porId('correo').focus();
  }

  mostrarErrorIngreso(mensaje) {
    aviso(porId('error-ingreso'), mensaje);
  }

  limpiarContrasena() {
    porId('contrasena').value = '';
  }

  mostrarPanel({ empresa, administradora, rol = '', fecha }) {
    porId('empresa').textContent = empresa;
    porId('marca').textContent = empresa.charAt(0).toUpperCase();
    porId('administradora').textContent = administradora;
    porId('rol-actual').textContent = rol;
    porId('rol-actual').hidden = !rol;
    porId('fecha').value = fecha;
    document.title = `${empresa} · Asistencia · MarcaQR`;
    mostrarSolo(VISTAS, 'panel');
  }

  /** Oculta lo que el rol no permite. Es comodidad: el servidor valida cada acción de todas formas. */
  aplicarPermisos({ altaEmpleados, administradoras, configuracion, historial }) {
    porId('abrir-alta-empleado').hidden = !altaEmpleados;
    if (!altaEmpleados) porId('form-empleado').hidden = true;
    porId('pestana-administradoras').hidden = !administradoras;
    porId('pestana-configuracion').hidden = !configuracion;
    porId('pestana-historial').hidden = !historial;
  }

  activarSeccion(seccion) {
    for (const pestana of document.querySelectorAll('.pestana')) {
      const activa = pestana.dataset.seccion === seccion;
      pestana.setAttribute('aria-selected', String(activa));
      pestana.tabIndex = activa ? 0 : -1;
      porId(`seccion-${pestana.dataset.seccion}`).hidden = !activa;
    }
  }

  // ---------- Asistencia del día ----------
  fecha() {
    return porId('fecha').value;
  }

  ponerFecha(fecha) {
    porId('fecha').value = fecha;
  }

  /** esHoy: «Volver a hoy» sobra; puedeAvanzar: no hay días futuros que ver. */
  mostrarNavegacionFecha({ esHoy, puedeAvanzar }) {
    porId('ir-a-hoy').hidden = esHoy;
    porId('dia-siguiente').disabled = !puedeAvanzar;
    const fecha = this.fecha();
    // Mediodía en Ecuador: el día de la semana sale bien sin importar la zona del equipo
    const largo = fecha ? fechaLarga(`${fecha}T12:00:00-05:00`) : '';
    porId('dia-escrito').textContent = esHoy ? `Hoy, ${enFrase(largo)}` : largo;
  }

  /** enVivo: es el día de hoy y se vuelve a pedir solo; hora: cuándo llegaron los datos. */
  mostrarActualizado({ enVivo, hora: cuando }) {
    porId('actualizado').hidden = !enVivo;
    porId('actualizado').textContent = enVivo ? `Se actualiza sola · ${cuando}` : '';
  }

  vaciarReporte() {
    porId('filas').replaceChildren();
  }

  /**
   * filas: ya filtradas. El resumen es del día completo.
   * mostrar: { fueraDeZona, sedes, filtro: { texto, estado }, total } (total: personas del día sin filtrar).
   */
  pintarReporte(filas, { presentes, aTiempo, atrasos, salieron, fueraDeZona, sinMarcar = 0 }, mostrar = {}) {
    porId('filas').replaceChildren(...filas.map((f) => this.#filaReporte(f, Boolean(mostrar.sedes))));
    etiquetarCeldas(porId('filas'));
    porId('k-presentes').textContent = presentes;
    porId('k-a-tiempo').textContent = aTiempo;
    porId('k-atrasos').textContent = atrasos;
    porId('k-salieron').textContent = salieron;
    porId('caja-fuera').hidden = !mostrar.fueraDeZona;
    porId('k-fuera').textContent = fueraDeZona;
    porId('caja-sin-marcar').hidden = !mostrar.sinMarcar;
    // Un día que no se trabaja no tiene atrasos ni puntualidad: esos dos indicadores sobran
    for (const filtro of ['ATRASO', 'A_TIEMPO']) {
      document.querySelector(`.indicador[data-filtro="${filtro}"]`).hidden = Boolean(mostrar.noLaborable);
    }
    porId('k-sin-marcar').textContent = sinMarcar;
    // Un cero no es una alerta: sin color
    for (const id of ['k-atrasos', 'k-a-tiempo', 'k-fuera', 'k-sin-marcar']) {
      porId(id).classList.toggle('indicador__valor--cero', porId(id).textContent === '0');
    }
    // Con un número impar de indicadores, el último ocupa la fila entera (en el celular no queda un hueco)
    const visibles = [...document.querySelectorAll('.indicadores .indicador')].filter((i) => !i.hidden);
    visibles.forEach((i, n) => i.classList.toggle('indicador--ancho', visibles.length % 2 === 1 && n === visibles.length - 1));
    listo('filas');

    const { texto = '', estado = null } = mostrar.filtro ?? {};
    const total = mostrar.total ?? filas.length;
    for (const indicador of document.querySelectorAll('.indicador[data-filtro]')) {
      indicador.setAttribute('aria-pressed', String(indicador.dataset.filtro === estado));
    }
    const filtrando = Boolean(estado) || texto.trim() !== '';
    porId('filtro-activo').hidden = !filtrando;
    porId('filtro-activo-texto').textContent = filtrando
      ? `${filas.length} de ${total}${estado ? ` · ${NOMBRE_FILTRO[estado]}` : ''}${texto.trim() ? ` · «${texto.trim()}»` : ''}`
      : '';
    porId('vacio').hidden = filas.length > 0;
    porId('vacio-texto').textContent = total === 0
      ? 'Todavía no hay marcaciones este día.'
      : 'Nadie coincide con lo que elegiste.';
    porId('vacio-quitar-filtros').hidden = total === 0;
  }

  mostrarErrorReporte(mensaje) {
    if (mensaje) listo('filas');
    aviso(porId('error'), mensaje);
  }

  // ---------- Resumen por período ----------
  mostrarVistaAsistencia(vista) {
    for (const boton of document.querySelectorAll('.segmento[data-vista]')) {
      boton.setAttribute('aria-pressed', String(boton.dataset.vista === vista));
    }
    porId('vista-dia').hidden = vista !== 'DIA';
    porId('vista-periodo').hidden = vista !== 'PERIODO';
    porId('vista-marcas').hidden = vista !== 'MARCAS';
  }

  mostrarPeriodo({ desde, hasta }) {
    porId('periodo-desde').value = desde;
    porId('periodo-hasta').value = hasta;
    porId('periodo-hasta').min = desde;
  }

  /** resumen: lo que respondió el backend; sedes: para el nombre de la sede de cada persona. */
  /** Tocar un encabezado de la tabla de novedades: manejador(columna). */
  alOrdenarPeriodo(manejador) {
    for (const boton of document.querySelectorAll('.tabla-periodo .orden')) {
      boton.addEventListener('click', () => manejador(boton.dataset.orden));
    }
  }

  /** employees ya vienen ordenados; orden: { columna, ascendente } para marcar el encabezado. */
  pintarPeriodo({ from, to, configured, employees }, { sedes = [], variasSedes = false, orden = null } = {}) {
    const diaFrase = (iso) => enFrase(fechaLarga(`${iso}T12:00:00-05:00`));
    for (const th of document.querySelectorAll('.tabla-periodo th[data-columna]')) {
      th.setAttribute('aria-sort', th.dataset.columna !== orden?.columna ? 'none'
        : (orden.ascendente ? 'ascending' : 'descending'));
    }
    const nombreSede = new Map(sedes.map((s) => [s.id, s.name]));
    porId('periodo-texto').textContent = `Del ${diaFrase(from)} al ${diaFrase(to)} · ${employees.length} `
      + `${employees.length === 1 ? 'persona' : 'personas'}`;
    porId('periodo-sin-horario').hidden = configured;
    porId('filas-periodo').replaceChildren(...employees.map((e) => {
      const tr = document.createElement('tr');
      const persona = celda();
      persona.firstChild.className = 'persona-celda';
      const baja = e.active ? null : `De baja${e.leftOn ? ` desde el ${fechaDia(e.leftOn)}` : ''}`;
      persona.firstChild.append(crear('span', 'persona-celda__nombre', e.name), crear('span', 'persona-celda__detalle',
        [`Código ${e.code}`, variasSedes ? nombreSede.get(e.siteId) : null, e.controlled ? null : 'Cargo de confianza',
          baja].filter(Boolean).join(' · ')));
      const numero = (valor, { alerta = false, texto = null } = {}) => {
        const td = crear('td', 'num');
        if (valor == null) {
          td.textContent = '—';
          td.classList.add('sin-dato');
          td.title = 'Cargo de confianza: no se controla';
        } else if (alerta && valor > 0) {
          td.append(crear('span', 'chip chip--ambar', String(valor)));
        } else {
          td.textContent = texto ?? valor;
          // Los ceros se ven atenuados: el ojo va a lo que sí pasó
          if (valor === 0) td.classList.add('cero');
        }
        return td;
      };
      tr.append(persona, numero(e.workingDays), numero(e.attendedDays), numero(e.justifiedDays),
        numero(e.absentDays, { alerta: true }), numero(e.pendingDays), numero(e.lateCount, { alerta: true }),
        numero(e.controlled ? e.lateMinutes : null, { texto: e.controlled ? horasYMinutos(e.lateMinutes) : null }),
        numero(e.incompleteWorkdays, { alerta: true }), numero(e.restDaysWorked),
        numero(e.workedMinutes, { texto: horasYMinutos(e.workedMinutes) }));
      return tr;
    }));
    etiquetarCeldas(porId('filas-periodo'));
    listo('filas-periodo');
    porId('vacio-periodo').hidden = employees.length > 0;
  }

  mostrarErrorPeriodo(mensaje) {
    if (mensaje) listo('filas-periodo');
    aviso(porId('error-periodo'), mensaje);
  }

  // ---------- Marcaciones crudas ----------
  /** Los selectores: todos los empleados (también los de baja) y, si hay más de una, las sedes. */
  prepararFiltrosMarcas(empleados, sedes) {
    const elegido = porId('marcas-empleado').value;
    const sedeElegida = porId('marcas-sede').value;   // al volver a la pestaña se ve lo que de verdad filtra
    porId('marcas-empleado').replaceChildren(opcion('', 'Todos'), ...[...empleados]
      .sort((a, b) => a.name.localeCompare(b.name, 'es'))
      .map((e) => opcion(e.id, `${e.name} (${e.code})${e.active ? '' : ' · de baja'}`)));
    porId('marcas-empleado').value = elegido;
    porId('marcas-sede').replaceChildren(opcion('', 'Todas'), ...sedes.map((s) => opcion(s.id, s.name)));
    porId('marcas-sede').value = sedeElegida;
    porId('campo-marcas-sede').hidden = sedes.length < 2;
  }

  mostrarRangoMarcas({ desde, hasta }) {
    porId('marcas-desde').value = desde;
    porId('marcas-hasta').value = hasta;
    porId('marcas-hasta').min = desde;
  }

  /** filas: ya recortadas y listas (filaDeMarca); total: cuántas trajo el backend. */
  pintarMarcas(filas, total, { desde, hasta }) {
    const dia = (iso) => fechaLarga(`${iso}T12:00:00-05:00`);
    porId('marcas-texto').textContent = `Del ${enFrase(dia(desde))} al ${enFrase(dia(hasta))} · ${total} `
      + `${total === 1 ? 'marcación' : 'marcaciones'}`;
    const recorte = porId('marcas-recorte');
    recorte.hidden = filas.length >= total;
    recorte.textContent = `Se muestran ${filas.length} de ${total}. El CSV trae todas.`;
    porId('filas-marcas').replaceChildren(...filas.map((f) => {
      const tr = document.createElement('tr');
      const persona = celda();
      persona.firstChild.className = 'persona-celda';
      persona.firstChild.append(crear('span', 'persona-celda__nombre', f.empleado),
        crear('span', 'persona-celda__detalle', `Código ${f.codigo}`));
      const detalle = celda();
      const chips = [
        f.motivo ? ['chip--neutro', `Manual · ${f.motivo}`] : null,
        f.autocorreccion ? ['chip--ambar', 'Autocorrección'] : null,
        f.otraSede ? ['chip--neutro', 'Otra sede'] : null,
        f.teletrabajo ? ['chip--neutro', 'Teletrabajo'] : null,
        f.fueraDeZona ? ['chip--ambar', 'Fuera de zona'] : null,
        f.borrada ? ['chip--neutro', 'Foto y ubicación borradas por plazo'] : null,
      ].filter(Boolean);
      detalle.firstChild.append(...chips.map(([clase, texto]) => crear('span', `chip ${clase}`, texto)));
      tr.append(texto(conDiaSemana(f.fecha)), texto(f.hora), persona, texto(f.tipo), texto(f.origen), texto(f.sede), detalle);
      return tr;
    }));
    etiquetarCeldas(porId('filas-marcas'));
    listo('filas-marcas');
    porId('vacio-marcas').hidden = total > 0;
  }

  mostrarErrorMarcas(mensaje) {
    if (mensaje) listo('filas-marcas');
    aviso(porId('error-marcas'), mensaje);
  }

  /** El BOM al inicio hace que Excel lea bien las tildes. */
  descargarCsv(contenido, nombreArchivo) {
    const enlace = document.createElement('a');
    enlace.href = URL.createObjectURL(new Blob(['﻿' + contenido], { type: 'text/csv;charset=utf-8' }));
    enlace.download = nombreArchivo;
    enlace.click();
    URL.revokeObjectURL(enlace.href);
  }

  #filaReporte({ nombre, iniciales, entrada, salida, atraso, estado, permiso, fotoEntrada, fotoSalida, lugarEntrada,
    lugarSalida }, conSede) {
    const tr = document.createElement('tr');
    const persona = celda();
    persona.firstChild.className = 'persona';
    const retrato = fotoEntrada ?? fotoSalida;
    persona.firstChild.append(
      retrato
        ? this.#miniatura(retrato, nombre, () => this.#verFotos(nombre, fotoEntrada, fotoSalida))
        : crear('span', 'avatar', iniciales),
      crear('span', null, nombre));

    const celdaEstado = celda();
    const [clase, etiqueta] = ESTADOS[estado] ?? ['chip--neutro', '—'];
    const texto = estado === 'ATRASO' ? `Atraso ${atraso} min`
      : estado === 'JUSTIFICADO' ? (TIPOS_PERMISO[permiso] ?? etiqueta) : etiqueta;
    celdaEstado.firstChild.append(crear('span', `chip ${clase}`, texto));

    tr.append(persona, marcacion(entrada, lugarEntrada, conSede), marcacion(salida, lugarSalida, conSede), celdaEstado);
    return tr;
  }

  // ---------- Fotos: se piden solo las visibles (loading="lazy") ----------
  #miniatura(marcacionId, nombre, alPulsar) {
    let boton = this.miniaturas.get(marcacionId);
    if (!boton) {
      boton = crear('button', 'miniatura');
      boton.type = 'button';
      boton.title = 'Ver fotos';
      boton.setAttribute('aria-label', `Ver fotos de ${nombre}`);
      const img = crear('img');
      img.src = urlFoto(marcacionId);
      img.loading = 'lazy';
      img.alt = '';
      boton.append(img);
      this.miniaturas.set(marcacionId, boton);
    }
    boton.onclick = alPulsar;
    return boton;
  }

  #verFotos(nombre, fotoEntrada, fotoSalida) {
    porId('titulo-fotos').textContent = nombre;
    const marco = (etiqueta, id) => {
      const figura = crear('figure', 'foto-marcacion');
      if (id) {
        const img = crear('img');
        img.src = urlFoto(id);
        img.alt = `${etiqueta} de ${nombre}`;
        figura.append(img);
      } else {
        figura.append(crear('div', 'foto-marcacion__vacia', 'Sin foto'));
      }
      figura.append(crear('figcaption', null, etiqueta));
      return figura;
    };
    porId('fotos').replaceChildren(marco('Entrada', fotoEntrada), marco('Salida', fotoSalida));
    porId('dialogo-fotos').showModal();
  }

  olvidarFotos() {
    this.miniaturas.clear();
    porId('fotos').replaceChildren();
  }

  // ---------- Empleados ----------
  /**
   * permitidas: { restablecerPin, bajaYReactivar, escritorio, liberarCelular, sedes, cambiarSede, cambiarModo,
   * teletrabajo, controlHorario } según el rol. buscando: la lista está filtrada por una búsqueda.
   */
  pintarEmpleados(empleados, permitidas, { buscando = false } = {}) {
    this.permitidas = permitidas;
    porId('filas-empleados').replaceChildren(...empleados.map((e) => this.#filaEmpleado(e)));
    etiquetarCeldas(porId('filas-empleados'));
    listo('filas-empleados');
    porId('vacio-empleados').hidden = empleados.length > 0;
    porId('vacio-empleados').textContent = buscando ? 'Nadie coincide con la búsqueda.' : 'Todavía no hay empleados.';
    // Si la ficha está abierta, se actualiza con lo que acaba de llegar del servidor
    const abierto = this.empleadoFicha && empleados.find((e) => e.id === this.empleadoFicha.id);
    if (abierto) this.#pintarFicha(abierto);
  }

  /** Con la ficha abierta, el error se ve dentro de ella; con el alta abierta, junto al formulario. */
  mostrarErrorEmpleados(mensaje) {
    const enFicha = porId('ficha-empleado').open;
    const enAlta = !porId('form-empleado').hidden;
    aviso(porId('error-ficha'), enFicha ? mensaje : null);
    aviso(porId('error-alta'), !enFicha && enAlta ? mensaje : null);
    aviso(porId('error-empleados'), !enFicha && !enAlta ? mensaje : null);
    if (mensaje) listo('filas-empleados');
  }

  /** Después de un alta: el formulario se limpia y se cierra (el PIN aparece debajo). */
  reiniciarFormEmpleado() {
    porId('form-empleado').reset();
    this.#cerrarDesplegable('abrir-alta-empleado', 'form-empleado');
  }

  mostrarPin(titulo, pin) {
    if (porId('ficha-empleado').open) porId('ficha-empleado').close();
    porId('titulo-pin').textContent = titulo;
    porId('pin-temporal').textContent = pin;
    porId('aviso-pin').hidden = false;
    porId('error-empleados').hidden = true;
    porId('aviso-pin').scrollIntoView({ behavior: 'smooth', block: 'center' });
    porId('aviso-pin').focus({ preventScroll: true });
  }

  ocultarPin() {
    porId('pin-temporal').textContent = '';   // que no quede en pantalla
    porId('aviso-pin').hidden = true;
  }

  /** El alta propone la forma de marcar por defecto de la empresa. */
  prepararAltaModo(modo) {
    porId('nuevo-modo').value = modo;
  }

  /** La fecha de ingreso propone hoy y se limita al mismo rango que el servidor. */
  prepararAltaIngreso({ hoy, min, max }) {
    const campo = porId('nuevo-ingreso');
    if (!campo.value) campo.value = hoy;
    campo.min = min;
    campo.max = max;
  }

  /** Las sedes activas para el alta; con una sola, el campo no se muestra (va a la principal). */
  prepararAltaSedes(sedes) {
    porId('campo-sede-empleado').hidden = sedes.length < 2;
    porId('nueva-sede').replaceChildren(...sedes.map((s) => opcion(s.id, s.name)));
  }

  #filaEmpleado(empleado) {
    const { code, name, position, active } = empleado;
    const tr = document.createElement('tr');
    if (!active) tr.className = 'fila--apagada';

    const persona = celda();
    persona.firstChild.className = 'persona-celda';
    persona.firstChild.append(crear('span', 'persona-celda__nombre', name),
      crear('span', 'persona-celda__detalle', [`Código ${code}`, position].filter(Boolean).join(' · ')));

    const estado = celda();
    estado.firstChild.append(...this.#chipsEmpleado(empleado));

    const acciones = celda();
    acciones.firstChild.className = 'celda-acciones';
    const gestionar = crear('button', 'boton boton--secundario boton--icono fila__abrir');
    gestionar.innerHTML = '<svg class="icono" aria-hidden="true"><use href="#i-siguiente"/></svg>';
    gestionar.title = 'Ver ficha';
    gestionar.type = 'button';
    gestionar.setAttribute('aria-label', `Ver la ficha de ${name}`);
    gestionar.addEventListener('click', () => this.#abrirFicha(empleado));
    acciones.firstChild.append(gestionar);
    // Toda la fila abre la ficha; el botón queda para el teclado y los lectores de pantalla
    tr.classList.add('fila--clicable');
    tr.addEventListener('click', (evento) => {
      if (!evento.target.closest('button, a, input, select') && !window.getSelection()?.toString()) {
        this.#abrirFicha(empleado);
      }
    });

    tr.append(persona, texto(empleado.sede ?? '—'), texto(MODOS[this.#modoDe(empleado)]), estado, acciones);
    return tr;
  }

  #modoDe(empleado) {
    return empleado.punchMode ?? (this.permitidas.escritorio ? 'DESK' : 'TABLET');
  }

  /** Los chips dicen solo lo que pide atención; «Activo» va solo si no hay nada más que decir. */
  #chipsEmpleado(empleado) {
    const { active, pinPending, celularDesde } = empleado;
    if (!active) return [crear('span', 'chip chip--neutro', 'De baja')];
    const chips = [];
    if (pinPending) chips.push(crear('span', 'chip chip--ambar', 'PIN por definir'));
    if (this.#modoDe(empleado) === 'DESK' && !celularDesde) chips.push(crear('span', 'chip chip--ambar', 'Sin celular'));
    if (empleado.remoteWorkUntil) {
      chips.push(crear('span', 'chip chip--neutro', `Teletrabajo hasta ${fechaDia(empleado.remoteWorkUntil)}`));
    }
    if (empleado.attendanceControlled === false) chips.push(crear('span', 'chip chip--neutro', 'Sin control de horario'));
    return chips.length ? chips : [crear('span', 'estado-tranquilo', 'Activo')];
  }

  // ---------- Ficha del empleado ----------
  #abrirFicha(empleado) {
    porId('periodos-teletrabajo').replaceChildren();
    porId('sin-teletrabajo').hidden = true;
    porId('form-teletrabajo').hidden = true;
    porId('form-teletrabajo').reset();
    this.mostrarErrorTeletrabajo(null);
    porId('ficha-periodos').replaceChildren();
    porId('ficha-periodos').hidden = true;
    porId('marcas-del-dia').replaceChildren();
    for (const form of porId('ficha-empleado').querySelectorAll('form:has(.plegable__abrir)')) plegar(form);
    this.mostrarErrorCorrecciones(null);
    porId('ficha-bloque-correcciones').hidden = !this.permitidas.corregirMarcas;
    this.#mostrarPestanaFicha('resumen');
    porId('lista-permisos').replaceChildren();
    porId('form-permiso').reset();
    porId('form-permiso').hidden = true;
    this.mostrarErrorPermisos(null);
    this.#pintarFicha(empleado);
    aviso(porId('error-ficha'), null);
    const ficha = porId('ficha-empleado');
    if (!ficha.open) ficha.showModal();
    ficha.scrollTop = 0;
    this.manejadorAccion('historial-laboral', empleado);
    porId('ficha-bloque-privacidad').hidden = true;   // se muestra cuando llega su estado
    if (empleado.active) this.manejadorAccion('privacidad', empleado);
    this.manejadorAccion('permisos', empleado);
    if (this.permitidas.corregirMarcas) this.manejadorAccion('correcciones', empleado);
    if (empleado.active && this.permitidas.teletrabajo) this.manejadorAccion('teletrabajo', empleado);
  }

  #pintarFicha(empleado) {
    this.empleadoFicha = empleado;
    const p = this.permitidas;
    const { code, name, position, active, pinPending, celularDesde } = empleado;
    const modo = this.#modoDe(empleado);
    const controlado = empleado.attendanceControlled !== false;

    porId('ficha-nombre').textContent = name;
    porId('ficha-sub').textContent = [`Código ${code}`, position].filter(Boolean).join(' · ');
    const chips = this.#chipsEmpleado(empleado).filter((c) => c.classList.contains('chip'));
    porId('ficha-estado').replaceChildren(...chips);
    porId('ficha-estado').hidden = !chips.length;
    porId('ficha-de-baja').hidden = active;
    porId('ficha-reactivar').hidden = !(!active && p.bajaYReactivar);
    porId('ficha-laboral').textContent = textoLaboral(empleado);

    // Dónde y cómo marca: editable solo con permiso y si está activo; se guarda con un botón, nunca al instante
    const sedes = p.sedes ?? [];
    const editaSede = Boolean(p.cambiarSede && active);
    const editaModo = Boolean(p.cambiarModo && active);
    porId('ficha-campo-sede').hidden = !editaSede;
    porId('ficha-sede').replaceChildren(...sedes.map((s) => opcion(s.id, s.name)));
    porId('ficha-sede').value = String(empleado.siteId);
    porId('ficha-campo-modo').hidden = !editaModo;
    porId('ficha-modo').value = modo;
    const lectura = [editaSede ? null : `Sede: ${empleado.sede ?? '—'}`, editaModo ? null : `Marca: ${MODOS[modo]}`]
      .filter(Boolean).join(' · ');
    porId('ficha-lectura').textContent = lectura;
    porId('ficha-lectura').hidden = !lectura;
    this.#revisarCambiosFicha();

    porId('ficha-bloque-teletrabajo').hidden = !(active && p.teletrabajo);

    porId('ficha-bloque-horario').hidden = !(active && p.controlHorario);
    porId('ficha-horario').textContent = controlado
      ? 'Tiene horario: sus atrasos se calculan.'
      : 'Cargo de confianza: marca, pero nunca tiene atraso.';
    porId('ficha-control-horario').textContent = controlado ? 'Quitar control de horario' : 'Volver a controlar';

    const muestraPin = Boolean(active && p.restablecerPin);
    const muestraCelular = Boolean(active && modo === 'DESK');
    porId('ficha-fila-pin').hidden = !muestraPin;
    porId('ficha-pin').textContent = pinPending ? 'Todavía no define su PIN.' : 'Ya definió su PIN.';
    porId('ficha-fila-celular').hidden = !muestraCelular;
    porId('ficha-celular').textContent = celularDesde
      ? `Celular registrado desde el ${fechaCorta(celularDesde)}.`
      : 'Todavía no registra su celular: se registra la primera vez que ingresa.';
    porId('ficha-liberar-celular').hidden = !(p.liberarCelular && celularDesde);
    porId('ficha-bloque-acceso').hidden = !muestraPin && !muestraCelular;

    porId('ficha-baja').hidden = !(active && p.bajaYReactivar);
    porId('ficha-pie').hidden = !(active && p.bajaYReactivar);
    this.#actualizarPestanasFicha();
    // Quien está de baja no tiene formulario: solo los datos en texto
    porId('form-ficha').querySelector('.ficha__titulo').hidden = !active;
  }

  #cambiosFicha() {
    const e = this.empleadoFicha;
    if (!e) return { sede: false, modo: false };
    return {
      sede: !porId('ficha-campo-sede').hidden && Number(porId('ficha-sede').value) !== e.siteId,
      modo: !porId('ficha-campo-modo').hidden && porId('ficha-modo').value !== this.#modoDe(e),
    };
  }

  /** «Guardar cambios» aparece solo cuando hay algo que guardar. */
  #revisarCambiosFicha() {
    const hay = this.#hayCambiosFicha();
    porId('guardar-ficha').disabled = !hay;
    porId('ficha-acciones-form').hidden = !hay;
  }

  /** Hay cambios sin guardar: la sede o la forma de marcar, o un formulario de «agregar» abierto con datos. */
  #hayCambiosFicha() {
    const ficha = porId('ficha-empleado');
    if (!ficha.open) return false;
    const { sede, modo } = this.#cambiosFicha();
    const formularioEmpezado = [...ficha.querySelectorAll('.plegable__cuerpo:not([hidden]) input')]
      .some((campo) => campo.value.trim() !== '');
    return sede || modo || formularioEmpezado;
  }

  #mostrarPestanaFicha(nombre) {
    for (const pestana of document.querySelectorAll('.ficha__pestana')) {
      const activa = pestana.dataset.pestana === nombre;
      pestana.setAttribute('aria-selected', String(activa));
      pestana.tabIndex = activa ? 0 : -1;
      porId(pestana.getAttribute('aria-controls')).hidden = !activa;
    }
  }

  /** Una pestaña sin nada que mostrar a este rol o a este empleado (p. ej. de baja) no aparece. */
  #actualizarPestanasFicha() {
    let activaOculta = false;
    for (const pestana of document.querySelectorAll('.ficha__pestana')) {
      const panel = porId(pestana.getAttribute('aria-controls'));
      const tieneAlgo = [...panel.children].some((bloque) => !bloque.hidden);
      pestana.hidden = !tieneAlgo;
      if (!tieneAlgo && pestana.getAttribute('aria-selected') === 'true') activaOculta = true;
    }
    if (activaOculta) this.#mostrarPestanaFicha('resumen');
  }

  async #cerrarFicha() {
    const ficha = porId('ficha-empleado');
    if (this.#hayCambiosFicha() && !(await this.confirmar(
      `¿Descartar los cambios de ${this.empleadoFicha?.name ?? 'este empleado'}? No se guardaron.`, 'Descartar', true))) {
      return;
    }
    ficha.close();
  }

  // ---------- Teletrabajo ----------
  /** puedeCambiar: la ADMIN agrega y quita; los demás solo ven. */
  mostrarTeletrabajo(empleado, periodos, puedeCambiar, hoy) {
    if (this.empleadoFicha?.id !== empleado.id) return;   // la ficha ya se cerró o es de otra persona
    porId('periodos-teletrabajo').replaceChildren(...periodos.map((p) => {
      const li = crear('li', 'periodos__fila');
      li.append(crear('span', null, p.from === p.to ? fechaDia(p.from) : `Del ${fechaDia(p.from)} al ${fechaDia(p.to)}`));
      if (p.from <= hoy && hoy <= p.to) li.append(crear('span', 'chip chip--exito', 'En curso'));
      if (puedeCambiar) {
        const quitar = crear('button', 'boton boton--secundario boton--compacto', 'Quitar');
        quitar.type = 'button';
        quitar.addEventListener('click', () => this.manejadorQuitarTeletrabajo(p));
        li.append(quitar);
      }
      return li;
    }));
    porId('sin-teletrabajo').hidden = periodos.length > 0;
    porId('form-teletrabajo').hidden = !puedeCambiar;
    porId('teletrabajo-desde').min = hoy;
    porId('teletrabajo-hasta').min = hoy;
  }

  /** Los anulados se ven tachados: el historial no se borra. */
  mostrarPermisos(empleado, permisos, puedeCambiar) {
    if (this.empleadoFicha?.id !== empleado.id) return;   // la ficha ya se cerró o es de otra persona
    porId('lista-permisos').replaceChildren(...permisos.map((p) => {
      const li = crear('li', 'periodos__fila');
      const fechas = p.from === p.to ? fechaDia(p.from) : `Del ${fechaDia(p.from)} al ${fechaDia(p.to)}`;
      const texto = crear('span', null, `${TIPOS_PERMISO[p.type] ?? p.type} · ${fechas}`);
      if (p.note) texto.title = p.note;
      li.append(texto);
      if (p.status === 'ANULADO') {
        texto.classList.add('tachado');
        li.append(crear('span', 'chip', 'Anulado'));
      } else if (puedeCambiar && p.status === 'APROBADO') {
        const anular = crear('button', 'boton boton--secundario boton--compacto', 'Anular');
        anular.type = 'button';
        anular.addEventListener('click', () => this.manejadorAnularPermiso(p));
        li.append(anular);
      }
      return li;
    }));
    porId('sin-permisos').hidden = permisos.length > 0;
    porId('form-permiso').hidden = !puedeCambiar;
  }

  mostrarErrorPermisos(mensaje) {
    aviso(porId('error-permisos'), mensaje);
  }

  limpiarFormPermiso() {
    plegar(porId('form-permiso'));
  }

  mostrarErrorTeletrabajo(mensaje) {
    aviso(porId('error-teletrabajo'), mensaje);
  }

  limpiarFormTeletrabajo() {
    plegar(porId('form-teletrabajo'));
  }

  // ---------- Accesos al panel ----------
  /** Su propia fila no tiene acciones: nadie cambia su rol ni se quita el acceso. */
  /** empleados: para elegir qué empleado es cada persona (la contadora que también marca). */
  pintarAdministradoras(administradoras, miCorreo, empleados = []) {
    this.empleadosParaVincular = empleados;
    porId('filas-administradoras').replaceChildren(
      ...administradoras.map((a) => this.#filaAdministradora(a, a.email === miCorreo)));
    etiquetarCeldas(porId('filas-administradoras'));
  }

  mostrarErrorAdministradoras(mensaje) {
    aviso(porId('error-administradoras'), mensaje);
  }

  reiniciarFormAdministradora() {
    porId('form-administradora').reset();
    this.#cerrarDesplegable('abrir-alta-administradora', 'form-administradora');
  }

  mostrarEnlace(titulo, enlace) {
    porId('titulo-enlace').textContent = titulo;
    porId('enlace-acceso').textContent = enlace;
    porId('aviso-enlace').hidden = false;
    porId('error-administradoras').hidden = true;
    porId('aviso-enlace').scrollIntoView({ behavior: 'smooth', block: 'center' });
    porId('aviso-enlace').focus({ preventScroll: true });
  }

  ocultarEnlace() {
    porId('enlace-acceso').textContent = '';   // que no quede en pantalla
    porId('aviso-enlace').hidden = true;
  }

  #filaAdministradora(administradora, esElla) {
    const { name, email, role, active, activated } = administradora;
    const tr = document.createElement('tr');
    if (!active) tr.className = 'fila--apagada';

    const rol = celda();
    if (esElla || !active) {
      rol.firstChild.append(crear('span', null, ROLES_CORTOS[role] ?? role));
    } else {
      const selector = crear('select', 'selector-tabla');
      selector.setAttribute('aria-label', `Qué puede hacer ${name}`);
      for (const [valor, etiqueta] of Object.entries(ROLES_CORTOS)) {
        const o = opcion(valor, etiqueta);
        o.selected = valor === role;
        selector.append(o);
      }
      const guardar = crear('button', 'boton boton--primario boton--compacto', 'Guardar');
      guardar.type = 'button';
      guardar.hidden = true;
      const cancelar = crear('button', 'boton boton--secundario boton--compacto', 'Cancelar');
      cancelar.type = 'button';
      cancelar.hidden = true;
      const mostrarBotones = () => {
        const cambio = selector.value !== role;
        guardar.hidden = !cambio;
        cancelar.hidden = !cambio;
      };
      selector.addEventListener('change', mostrarBotones);
      cancelar.addEventListener('click', () => { selector.value = role; mostrarBotones(); selector.focus(); });
      guardar.addEventListener('click', () => this.manejadorAccionAdministradora('rol', administradora, selector.value));
      rol.firstChild.append(selector, guardar, cancelar);
    }

    const vinculo = celda();
    const empleados = this.empleadosParaVincular ?? [];
    const vinculado = empleados.find((e) => e.id === administradora.employeeId);
    if (!active) {
      vinculo.firstChild.append(crear('span', null, vinculado ? vinculado.name : '—'));
    } else if (esElla && vinculado) {
      // Su propio vínculo no lo cambia ella (lo hace otra ADMIN): así nadie se desvincula para corregirse
      const texto = crear('span', null, `${vinculado.name} (${vinculado.code})`);
      texto.title = 'Solo otra persona con Administración puede cambiarlo';
      vinculo.firstChild.append(texto);
    } else {
      const actual = administradora.employeeId == null ? '' : String(administradora.employeeId);
      const selector = crear('select', 'selector-tabla');
      selector.setAttribute('aria-label', `Qué empleado es ${name}`);
      selector.append(opcion('', '— No marca'), ...empleados.map((e) => opcion(e.id, `${e.name} (${e.code})`)));
      selector.value = actual;
      const guardar = crear('button', 'boton boton--primario boton--compacto', 'Guardar');
      guardar.type = 'button';
      guardar.hidden = true;
      selector.addEventListener('change', () => { guardar.hidden = selector.value === actual; });
      guardar.addEventListener('click', () => this.manejadorAccionAdministradora('empleado', administradora,
        selector.value ? Number(selector.value) : null));
      vinculo.firstChild.append(selector, guardar);
    }

    const estado = celda();
    if (!active) {
      estado.firstChild.append(crear('span', 'chip chip--neutro', 'Sin acceso'));
    } else if (!activated) {
      estado.firstChild.append(crear('span', 'chip chip--ambar', 'Sin activar'));
    } else {
      estado.firstChild.append(crear('span', 'chip chip--exito', 'Activo'));
    }
    if (esElla) {
      estado.firstChild.append(crear('span', 'chip chip--neutro', 'Tú'));
    }

    const acciones = celda();
    acciones.firstChild.className = 'celda-acciones';
    if (!esElla && active) {
      acciones.firstChild.append(
        this.#botonAdministradora(activated ? 'Nueva contraseña' : 'Reenviar enlace', 'enlace', administradora),
        this.#botonAdministradora('Quitar acceso', 'baja', administradora, 'boton--peligro-texto'));
    }

    tr.append(texto(name), texto(email), rol, vinculo, estado, acciones);
    return tr;
  }

  #botonAdministradora(etiqueta, accion, administradora, extra = 'boton--secundario') {
    const boton = crear('button', `boton ${extra} boton--compacto`, etiqueta);
    boton.type = 'button';
    boton.addEventListener('click', () => this.manejadorAccionAdministradora(accion, administradora));
    return boton;
  }

  // ---------- Reglas de marcación ----------
  mostrarReglas({ minIntervalSeconds, maxWorkdayHours, outOfZone, validateNetwork, byDefault }) {
    const intervalo = porId('regla-intervalo');
    // Un valor guardado que no está en la lista (p. ej. 45 s) se muestra tal cual, para no cambiarlo sin querer
    intervalo.querySelector('[data-propio]')?.remove();
    if (![...intervalo.options].some((o) => Number(o.value) === minIntervalSeconds)) {
      const propio = opcion(minIntervalSeconds, `${duracion(minIntervalSeconds)} (el actual)`);
      propio.dataset.propio = '';
      intervalo.prepend(propio);
    }
    intervalo.value = String(minIntervalSeconds);
    porId('regla-jornada').value = maxWorkdayHours;
    porId('regla-fuera-de-zona').value = outOfZone;
    porId('regla-validar-red').checked = validateNetwork;
    porId('reglas-por-defecto').hidden = !byDefault;
    delete porId('form-reglas').dataset.sucio;
  }

  // ---------- Aviso de privacidad ----------
  /** verPrevia(borrador) · publicar(borrador). borrador: { texto, contacto, dias } del formulario. */
  alAviso({ verPrevia, publicar }) {
    const borrador = () => ({
      texto: porId('privacidad-texto').value,
      contacto: porId('privacidad-contacto').value,
      dias: Number.parseInt(porId('privacidad-dias').value, 10),
    });
    porId('privacidad-ver').addEventListener('click', () => verPrevia(borrador()));
    porId('form-privacidad').addEventListener('submit', (evento) => {
      evento.preventDefault();
      publicar(borrador());
    });
  }

  /** El aviso vigente. La vista previa muestra el publicado hasta que se pida la de un borrador. */
  mostrarAviso({ number, byDefault, text, contact, retentionDays, preview, publishedAt, defaultContact }) {
    porId('privacidad-estado').textContent = byDefault
      ? 'Hoy rige la plantilla base del sistema. Revísala con tu asesor legal y ajústala a tu empresa antes de publicar.'
      : `Rige la versión ${number}, publicada el ${fechaCorta(publishedAt)}.`;
    porId('privacidad-texto').value = text;
    porId('privacidad-contacto').value = contact ?? '';
    porId('privacidad-contacto-ayuda').textContent = `Si lo dejas vacío: «${defaultContact}».`;
    porId('privacidad-dias').value = retentionDays;
    this.mostrarVistaPreviaAviso(preview);
    delete porId('form-privacidad').dataset.sucio;
  }

  /** Texto plano: textContent, nunca innerHTML (lo escribe una persona). */
  mostrarVistaPreviaAviso(texto) {
    porId('privacidad-previa').textContent = texto ?? '';
    porId('privacidad-previa-bloque').hidden = !texto;
  }

  mostrarErrorAviso(mensaje) {
    aviso(porId('error-privacidad'), mensaje);
  }

  /** En la ficha: qué versión aceptó. null = no se pudo saber (el bloque no se muestra). */
  mostrarAcuseAviso(texto) {
    porId('ficha-privacidad').textContent = texto ?? '';
    porId('ficha-bloque-privacidad').hidden = !texto;
    this.#actualizarPestanasFicha();
  }

  // ---------- Feriados ----------
  /** cambiarAnio(-1 | +1) · importar() · guardar({ id, fecha, nombre }) · quitar(feriado) */
  alFeriados({ cambiarAnio, importar, guardar, quitar }) {
    porId('feriados-anterior').addEventListener('click', () => cambiarAnio(-1));
    porId('feriados-siguiente').addEventListener('click', () => cambiarAnio(1));
    porId('feriados-importar').addEventListener('click', () => importar());
    porId('form-feriado').addEventListener('submit', (evento) => {
      evento.preventDefault();
      guardar({ id: this.feriadoEditado?.id ?? null, fecha: porId('feriado-fecha').value,
        nombre: porId('feriado-nombre').value });
    });
    porId('cancelar-feriado').addEventListener('click', () => this.editarFeriado(null));
    this.quitarFeriado = quitar;
  }

  /** editable: solo la ADMIN ve los botones y el formulario. */
  pintarFeriados({ year, holidays, templateAvailable }, { editable }) {
    porId('feriados-anio').textContent = String(year);
    const importar = porId('feriados-importar');
    importar.textContent = `Cargar feriados nacionales de ${year}`;
    importar.hidden = !(editable && templateAvailable);
    porId('feriados-sin-plantilla').hidden = !(editable && !templateAvailable);
    porId('feriados-vacio').hidden = holidays.length > 0 || !porId('feriados-sin-plantilla').hidden;
    porId('lista-feriados').replaceChildren(...holidays.map((f) => this.#filaFeriado(f, editable)));
    porId('form-feriado').hidden = !editable;
    if (!this.feriadoEditado) {
      porId('feriado-fecha').min = `${year}-01-01`;
      porId('feriado-fecha').max = `${year}-12-31`;
    }
  }

  #filaFeriado(feriado, editable) {
    const li = crear('li', 'periodos__fila');
    li.append(crear('span', null, `${diaDeFeriado(feriado.date)} · ${feriado.name}`));
    if (feriado.origin === 'PLANTILLA') li.append(crear('span', 'chip', 'Nacional'));
    if (editable) {
      const cambiar = crear('button', 'boton boton--secundario boton--compacto', 'Cambiar');
      cambiar.type = 'button';
      cambiar.addEventListener('click', () => this.editarFeriado(feriado));
      const quitar = crear('button', 'boton boton--secundario boton--compacto', 'Quitar');
      quitar.type = 'button';
      quitar.addEventListener('click', () => this.quitarFeriado(feriado));
      li.append(cambiar, quitar);
    }
    return li;
  }

  /** feriado null = volver a «Agregar». */
  editarFeriado(feriado) {
    this.feriadoEditado = feriado;
    porId('titulo-form-feriado').textContent = feriado ? 'Cambiar feriado' : 'Agregar un feriado';
    porId('guardar-feriado').textContent = feriado ? 'Guardar cambio' : 'Agregar feriado';
    porId('cancelar-feriado').hidden = !feriado;
    porId('feriado-fecha').value = feriado?.date ?? '';
    porId('feriado-nombre').value = feriado?.name ?? '';
    porId('feriado-fecha').min = '';   // un traslado puede cambiar de año (31/12 → 02/01)
    porId('feriado-fecha').max = '';
    aviso(porId('error-feriados'), null);
    if (feriado) porId('feriado-nombre').focus();
  }

  mostrarErrorFeriados(mensaje) {
    aviso(porId('error-feriados'), mensaje);
  }

  mostrarErrorReglas(mensaje) {
    aviso(porId('error-reglas'), mensaje);
  }

  mostrarExitoReglas(mensaje) {
    this.mostrarExito(mensaje);
  }

  // ---------- Horario de la empresa ----------
  /**
   * current: el que rige hoy (o null); upcoming: los programados. El formulario parte del último programado o del
   * actual; si no hay ninguno, de lunes a viernes 08:00–17:00 (una sugerencia: no rige hasta que se guarde).
   */
  mostrarHorario({ current, upcoming, today }) {
    const actual = porId('horario-actual');
    actual.replaceChildren();
    if (current) {
      actual.append(crear('strong', null, 'Rige hoy: '), `${resumenHorario(current)}`,
        crear('span', 'silencioso', ` (desde el ${fechaDia(current.from)})`));
      actual.className = 'horario-actual';
    } else {
      actual.textContent = 'Tu empresa aún no tiene horario: el reporte no muestra atrasos hasta que lo guardes.';
      actual.className = 'aviso aviso--naranja';
    }
    porId('horarios-programados').replaceChildren(...upcoming.map((h) => {
      const li = crear('li', 'periodos__fila');
      li.append(crear('span', null, `Desde el ${fechaDia(h.from)}: ${resumenHorario(h)}`),
        crear('span', 'chip chip--neutro', 'Programado'));
      const cancelar = crear('button', 'boton boton--secundario boton--compacto', 'Cancelar');
      cancelar.type = 'button';
      cancelar.setAttribute('aria-label', `Cancelar el horario que rige desde el ${fechaDia(h.from)}`);
      cancelar.addEventListener('click', () => this.manejadorCancelarHorario(h));
      li.append(cancelar);
      return li;
    }));
    const base = upcoming.at(-1) ?? current;
    const horas = new Map((base?.days ?? [['MONDAY'], ['TUESDAY'], ['WEDNESDAY'], ['THURSDAY'], ['FRIDAY']]
      .map(([day]) => ({ day, start: '08:00', end: '17:00' }))).map((d) => [d.day, d]));
    porId('horario-desde').min = today;
    porId('horario-desde').value = today;
    porId('horario-tolerancia').value = base?.toleranceMinutes ?? 5;
    porId('dias-horario').replaceChildren(...DIAS.map(([dia, nombre]) => {
      const tr = document.createElement('tr');
      const trabaja = crear('input');
      trabaja.type = 'checkbox';
      trabaja.id = `trabaja-${dia}`;
      trabaja.checked = horas.has(dia);
      trabaja.setAttribute('aria-label', `${nombre}: se trabaja`);
      const entrada = campoHora(`entrada-${dia}`, `${nombre}: entrada`, horas.get(dia)?.start ?? '08:00');
      const salida = campoHora(`salida-${dia}`, `${nombre}: salida`, horas.get(dia)?.end ?? '17:00');
      const activar = () => {
        entrada.disabled = !trabaja.checked;
        salida.disabled = !trabaja.checked;
        tr.classList.toggle('fila--apagada', !trabaja.checked);
      };
      trabaja.addEventListener('change', activar);   // solo visual
      activar();
      const conInput = (input) => { const td = celda(); td.firstChild.append(input); return td; };
      tr.append(texto(nombre), conInput(trabaja), conInput(entrada), conInput(salida));
      return tr;
    }));
    etiquetarCeldas(porId('dias-horario'));
    delete porId('form-horario').dataset.sucio;
  }

  mostrarErrorHorario(mensaje) {
    aviso(porId('error-horario'), mensaje);
  }

  mostrarExitoHorario(mensaje) {
    this.mostrarExito(mensaje);
  }

  // ---------- Historial de cambios ----------
  /** entradas: ya descritas ({ fecha, quien, accion, detalles }). agregar: «Ver más» suma filas al final. */
  pintarHistorial(entradas, { agregar = false, hayMas = false } = {}) {
    listo('filas-historial');
    const filas = entradas.map(({ fecha, quien, accion, detalles }) => {
      const tr = document.createElement('tr');
      const cambio = celda();
      cambio.firstChild.append(crear('strong', null, accion));
      if (detalles.length) {
        const lista = crear('ul', 'cambios');
        lista.append(...detalles.map((d) => crear('li', null, d)));
        cambio.firstChild.append(lista);
      }
      tr.append(texto(`${fechaCorta(fecha)} ${hora(fecha)}`), texto(quien), cambio);
      return tr;
    });
    if (agregar) {
      porId('filas-historial').append(...filas);
    } else {
      porId('filas-historial').replaceChildren(...filas);
    }
    etiquetarCeldas(porId('filas-historial'));
    porId('historial-vacio').hidden = agregar || entradas.length > 0;
    porId('ver-mas-historial').hidden = !hayMas;
  }

  /** manejador(periodo, { desde, hasta }): corregir las fechas de un período. */
  alCorregirPeriodo(manejador) {
    this.manejadorCorregirPeriodo = manejador;
  }

  /**
   * Sus períodos en la empresa. Sin permiso para corregir, la lista solo aporta si se fue y volvió (más de uno);
   * con permiso se ve siempre, porque el primer ingreso también se puede corregir.
   */
  mostrarHistorialLaboral(periodos, { corregir = false } = {}) {
    const lista = porId('ficha-periodos');
    lista.replaceChildren(...periodos.map((p) => this.#filaPeriodo(p, corregir)));
    lista.hidden = corregir ? periodos.length === 0 : periodos.length < 2;
  }

  #filaPeriodo(periodo, corregir) {
    const li = crear('li', 'periodos__fila');
    li.append(crear('span', null, periodoLaboral(periodo)));
    if (!corregir) return li;
    const boton = crear('button', 'boton boton--secundario boton--compacto', 'Corregir');
    boton.type = 'button';
    boton.addEventListener('click', () => li.replaceWith(this.#editorPeriodo(periodo)));
    li.append(boton);
    return li;
  }

  /** En la misma fila: el inicio y, si ya terminó, el fin. El abierto sigue abierto (para cerrarlo, la baja). */
  #editorPeriodo(periodo) {
    const li = crear('li', 'periodos__fila periodos__fila--editando');
    const fecha = (etiqueta, valor) => {
      const campo = crear('label', 'campo campo--compacto');
      const input = crear('input');
      input.type = 'date';
      input.value = valor;
      campo.append(crear('span', null, etiqueta), input);
      return [campo, input];
    };
    const [campoDesde, desde] = fecha('Desde', periodo.from);
    li.append(campoDesde);
    let hasta = null;
    if (periodo.to) {
      const [campoHasta, inputHasta] = fecha('Hasta', periodo.to);
      hasta = inputHasta;
      li.append(campoHasta);
    }
    const guardar = crear('button', 'boton boton--primario boton--compacto', 'Guardar');
    guardar.type = 'button';
    guardar.addEventListener('click', () => this.manejadorCorregirPeriodo(periodo,
      { desde: desde.value, hasta: hasta ? hasta.value : null }));
    const cancelar = crear('button', 'boton boton--secundario boton--compacto', 'Cancelar');
    cancelar.type = 'button';
    cancelar.addEventListener('click', () => li.replaceWith(this.#filaPeriodo(periodo, true)));
    li.append(guardar, cancelar);
    return li;
  }

  mostrarErrorHistorial(mensaje) {
    if (mensaje) listo('filas-historial');
    aviso(porId('error-historial'), mensaje);
  }

  // ---------- Configuración: cómo se marca y sedes ----------
  mostrarConfiguracion({ punchMode }) {
    this.modoGuardado = punchMode;
    for (const o of document.querySelectorAll('input[name="modo"]')) {
      o.checked = o.value === punchMode;
      o.closest('.opcion-modo').querySelector('.opcion-modo__actual').hidden = o.value !== punchMode;
    }
    this.#actualizarRequisito();
    this.#actualizarGuardarModo();
  }

  /** Guardar solo tiene sentido si la opción elegida no es la que ya rige. */
  #actualizarGuardarModo() {
    const elegido = document.querySelector('input[name="modo"]:checked')?.value;
    const sinCambios = !elegido || elegido === this.modoGuardado;
    porId('guardar-modo').disabled = sinCambios;
    porId('modo-sin-cambios').hidden = !sinCambios;
  }

  pintarSedes(sedes) {
    this.sedes = sedes ?? [];
    porId('filas-sedes').replaceChildren(...this.sedes.map((sede) => this.#filaSede(sede)));
    etiquetarCeldas(porId('filas-sedes'));
    this.#actualizarRequisito();
  }

  mostrarErrorSedes(mensaje) {
    aviso(porId('error-sedes'), mensaje);
  }

  mostrarErrorSede(mensaje) {
    aviso(porId('error-sede'), mensaje);
  }

  /** Se intentó guardar «Desde su computadora» sin la oficina ubicada: el mapa aparece ahí mismo. */
  pedirUbicacionPrincipal() {
    this.#mostrarParte('modo');
    const escritorio = document.querySelector('input[name="modo"][value="DESK"]');
    escritorio.checked = true;
    this.#actualizarRequisito({ abrir: true });
    this.#actualizarGuardarModo();
  }

  /**
   * sede null = agregar una nueva. enOficina: el editor se abre debajo de «Desde su computadora», solo para ubicar
   * la sede principal (sin nombre ni la opción «tiene ubicación»).
   */
  abrirEditorSede(sede, { enOficina = false } = {}) {
    this.sedeEditada = sede;
    this.editorEnOficina = enOficina;
    const form = porId('form-sede');
    porId(enOficina ? 'ranura-editor-oficina' : 'ranura-editor-sedes').append(form);
    if (!enOficina) this.#mostrarParte('sedes');
    porId('titulo-editor-sede').textContent = enOficina
      ? '¿Dónde está tu oficina principal?'
      : (sede ? `Editar «${sede.name}»` : 'Agregar sede');
    porId('nombre-sede').value = sede?.name ?? '';
    porId('nombre-sede').closest('.campo').hidden = enOficina;
    porId('opcion-con-ubicacion').hidden = enOficina;
    const conUbicacion = enOficina || !sede || sede.latitude != null;
    porId('sede-con-ubicacion').checked = conUbicacion;
    porId('radio').value = sede?.radiusM ?? 150;
    porId('coordenadas-pegadas').value = '';
    porId('guardar-sede').textContent = enOficina && this.modoGuardado !== 'DESK'
      ? 'Guardar ubicación y activar'
      : (enOficina ? 'Guardar ubicación' : 'Guardar sede');
    this.punto = sede?.latitude != null ? { lat: sede.latitude, lng: sede.longitude } : null;
    this.mostrarErrorSede(null);
    form.hidden = false;
    this.#mostrarBloqueEscritorio(conUbicacion);
    this.#actualizarRequisito();
    form.scrollIntoView({ behavior: 'smooth', block: 'start' });
    (enOficina ? porId('mi-ubicacion') : porId('nombre-sede')).focus({ preventScroll: true });
  }

  cerrarEditorSede() {
    this.sedeEditada = null;
    const estabaEnOficina = this.editorEnOficina;
    this.editorEnOficina = false;
    const form = porId('form-sede');
    form.hidden = true;
    porId('ranura-editor-sedes').append(form);
    if (estabaEnOficina) this.#actualizarRequisito();
  }

  #filaSede(sede) {
    const { name, main, active, latitude, radiusM } = sede;
    const tr = document.createElement('tr');
    if (!active) tr.className = 'fila--apagada';
    const nombre = celda();
    nombre.firstChild.append(crear('span', 'persona-celda__nombre', name));
    if (main) nombre.firstChild.append(crear('span', 'chip chip--neutro', 'Principal'));
    const estado = celda();
    estado.firstChild.append(crear('span', active ? 'chip chip--exito' : 'chip chip--neutro', active ? 'Activa' : 'Desactivada'));
    const acciones = celda();
    acciones.firstChild.className = 'celda-acciones';
    acciones.firstChild.append(this.#botonSede('Editar', 'editar', sede));
    if (active && !main) acciones.firstChild.append(this.#botonSede('Desactivar', 'desactivar', sede, 'boton--peligro-texto'));
    if (!active) acciones.firstChild.append(this.#botonSede('Reactivar', 'reactivar', sede));
    tr.append(nombre, texto(latitude != null ? `Radio de ${radiusM} m` : 'Sin ubicación (solo tablets)'), estado, acciones);
    return tr;
  }

  #botonSede(etiqueta, accion, sede, extra = 'boton--secundario') {
    const boton = crear('button', `boton ${extra} boton--compacto`, etiqueta);
    boton.type = 'button';
    boton.setAttribute('aria-label', `${etiqueta} ${sede.name}`);
    boton.addEventListener('click', () => this.manejadorAccionSede(accion, sede));
    return boton;
  }

  mostrarErrorConfiguracion(mensaje) {
    aviso(porId('error-configuracion'), mensaje);
    if (mensaje) porId('error-configuracion').scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }

  mostrarExitoConfiguracion(mensaje) {
    this.mostrarExito(mensaje);
  }

  #mostrarParte(parte) {
    for (const p of PARTES) {
      porId(`parte-${p}`).hidden = p !== parte;
    }
    for (const boton of document.querySelectorAll('.subpestana')) {
      if (boton.dataset.parte === parte) boton.setAttribute('aria-current', 'true');
      else boton.removeAttribute('aria-current');
    }
  }

  /**
   * «Desde su computadora» necesita la sede principal ubicada. Si lo está, se ve un resumen; si no, el mapa se abre
   * debajo de la opción (abrir: solo cuando la administradora la acaba de elegir).
   */
  #actualizarRequisito({ abrir = false } = {}) {
    const escritorio = document.querySelector('input[name="modo"]:checked')?.value === 'DESK';
    const principal = this.sedes.find((s) => s.main);
    const ubicada = principal?.latitude != null;
    porId('requisito-escritorio').hidden = !escritorio;
    if (!escritorio && this.editorEnOficina) {
      this.cerrarEditorSede();
      return;
    }
    if (escritorio && abrir && !ubicada && !this.editorEnOficina && principal) {
      this.abrirEditorSede(principal, { enOficina: true });
      return;
    }
    const resumen = porId('resumen-oficina');
    resumen.hidden = !escritorio || this.editorEnOficina;
    resumen.classList.toggle('requisito__resumen--falta', !ubicada);
    resumen.querySelector('use').setAttribute('href', ubicada ? '#i-ok' : '#i-aviso');
    const guardado = this.modoGuardado === 'DESK';
    porId('titulo-oficina').textContent = !ubicada ? 'Falta un paso:'
      : (guardado ? 'Se puede marcar en:' : 'Al guardar, se podrá marcar en:');
    porId('texto-oficina').textContent = ubicada
      ? `${principal.name}, en un radio de ${principal.radiusM} m.`
      : 'ubicar la oficina principal en el mapa.';
    porId('cambiar-ubicacion-oficina').textContent = ubicada ? 'Cambiar ubicación' : 'Ubicarla ahora';
    porId('acciones-modo').hidden = this.editorEnOficina;
  }

  #abrirEditorOficina() {
    const principal = this.sedes.find((s) => s.main);
    if (principal) this.abrirEditorSede(principal, { enOficina: true });
  }

  #mostrarBloqueEscritorio(visible) {
    porId('bloque-escritorio').hidden = !visible;
    if (!visible) {
      return;
    }
    this.#prepararMapa();
    this.mapa.invalidateSize();   // Leaflet mide el contenedor: hay que avisarle después de mostrarlo o moverlo
    if (this.punto) {
      this.mapa.setView([this.punto.lat, this.punto.lng], 17);
    }
    this.#pintarPunto();
  }

  /** OpenStreetMap: gratis y sin API key; pide mostrar el crédito y no abusar de sus servidores. */
  #prepararMapa() {
    if (this.mapa) {
      return;
    }
    this.mapa = window.L.map(porId('mapa')).setView([-1.83, -78.18], 6);   // Ecuador completo
    window.L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(this.mapa);
    this.mapa.on('click', (evento) => this.#elegir(evento.latlng));
  }

  #elegir({ lat, lng }) {
    this.punto = { lat: redondear(lat), lng: redondear(lng) };
    this.#pintarPunto();
  }

  #pintarPunto() {
    const radio = Number(porId('radio').value);
    porId('valor-radio').textContent = radio;
    if (!this.punto) {
      porId('coordenadas').textContent = 'Todavía no se eligió la ubicación.';
      this.marcador?.remove();   // el de la sede anterior no se queda en el mapa
      this.circulo?.remove();
      this.marcador = null;
      this.circulo = null;
      return;
    }
    const posicion = [this.punto.lat, this.punto.lng];
    if (!this.marcador) {
      this.marcador = window.L.marker(posicion, { draggable: true, title: 'Oficina' }).addTo(this.mapa);
      this.marcador.on('dragend', () => this.#elegir(this.marcador.getLatLng()));
      this.circulo = window.L.circle(posicion, { radius: radio }).addTo(this.mapa);
    }
    this.marcador.setLatLng(posicion);
    this.circulo.setLatLng(posicion).setRadius(radio);
    porId('coordenadas').textContent = `Ubicación elegida: ${this.punto.lat}, ${this.punto.lng}`;
  }

  #usarMiUbicacion() {
    if (!navigator.geolocation) {
      this.mostrarErrorSede('Este navegador no puede dar tu ubicación. Toca el mapa o pega las coordenadas.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        this.mostrarErrorSede(null);
        this.#elegir({ lat: coords.latitude, lng: coords.longitude });
        this.mapa.setView([this.punto.lat, this.punto.lng], 17);
      },
      (error) => this.mostrarErrorSede(`${MOTIVOS_UBICACION[error.code] ?? 'No se pudo obtener tu ubicación.'} `
        + 'También puedes tocar el mapa o pegar las coordenadas.'),
      { enableHighAccuracy: true, timeout: 10_000 },
    );
  }

  /** «-2.170998, -79.922359» (como lo copia Google Maps) o con punto y coma. */
  #usarCoordenadas() {
    const numeros = porId('coordenadas-pegadas').value.match(/-?\d+(?:[.,]\d+)?/g)?.map((n) => Number(n.replace(',', '.')));
    const [lat, lng] = numeros ?? [];
    if (numeros?.length !== 2 || Math.abs(lat) > 90 || Math.abs(lng) > 180) {
      this.mostrarErrorSede('Escribe la latitud y la longitud separadas por una coma, por ejemplo: -2.170998, -79.922359');
      return;
    }
    this.mostrarErrorSede(null);
    this.#elegir({ lat, lng });
    this.mapa.setView([this.punto.lat, this.punto.lng], 17);
  }

  // ---------- Cambios sin guardar ----------
  #formularioSucio() {
    return FORMULARIOS_CON_CAMBIOS.some((id) => {
      const form = porId(id);
      return form.dataset.sucio && !form.closest('.parte').hidden && !porId('seccion-configuracion').hidden;
    });
  }

  /** true si se puede salir: no hay cambios, o la administradora acepta descartarlos. */
  async #puedeDejarCambios() {
    if (!this.#formularioSucio()) return true;
    const descartar = await this.confirmar('¿Descartar los cambios? Todavía no se guardaron.', 'Descartar', true);
    if (descartar) {
      for (const id of ['form-reglas', 'form-horario']) delete porId(id).dataset.sucio;
      this.manejadorDescartarConfiguracion();   // vuelve a pintar lo que está guardado
    }
    return descartar;
  }

  /** Al descartar cambios de Configuración, el presentador vuelve a pintar lo guardado. */
  alDescartarConfiguracion(manejador) {
    this.manejadorDescartarConfiguracion = manejador;
  }

  // ---------- Utilidades de pantalla ----------
  /** Un formulario que se abre con su botón y se cierra con «Cancelar». */
  #desplegable(idBoton, idForm, idCancelar, idPrimerCampo) {
    porId(idBoton).addEventListener('click', () => {
      const abierto = !porId(idForm).hidden;
      if (abierto) {
        this.#cerrarDesplegable(idBoton, idForm);
        return;
      }
      porId(idForm).hidden = false;
      porId(idBoton).setAttribute('aria-expanded', 'true');
      porId(idPrimerCampo).focus();
    });
    porId(idCancelar).addEventListener('click', () => {
      porId(idForm).reset();
      this.#cerrarDesplegable(idBoton, idForm);
      porId(idBoton).focus();
    });
  }

  #cerrarDesplegable(idBoton, idForm) {
    porId(idForm).hidden = true;
    porId(idBoton).setAttribute('aria-expanded', 'false');
    for (const error of porId(idForm).querySelectorAll('.aviso--peligro')) error.hidden = true;
  }

  #moverPestana(evento) {
    const visibles = [...document.querySelectorAll('.pestana')].filter((p) => !p.hidden);
    const actual = visibles.indexOf(document.activeElement);
    if (actual === -1) return;
    const destino = { ArrowRight: actual + 1, ArrowLeft: actual - 1, Home: 0, End: visibles.length - 1 }[evento.key];
    if (destino === undefined) return;
    evento.preventDefault();
    const pestana = visibles[(destino + visibles.length) % visibles.length];
    pestana.focus();
    pestana.click();
  }
}

/** Roles con el nombre que se entiende sin explicación. */
const ROLES_CORTOS = {
  READER: 'Solo ver',
  SUPPORT: 'Ver y restablecer PIN',
  ADMIN: 'Todo',
};

/** «L–V 08:00–17:00 · S 08:00–12:00 · gracia 5 min» (días seguidos con las mismas horas se agrupan). */
function resumenHorario({ days, toleranceMinutes }) {
  const porDia = new Map(days.map((d) => [d.day, `${d.start.slice(0, 5)}–${d.end.slice(0, 5)}`]));
  const grupos = [];
  DIAS.forEach(([dia, nombre]) => {
    const horas = porDia.get(dia);
    const ultimo = grupos.at(-1);
    if (horas && ultimo?.horas === horas && ultimo.hasta === DIAS.findIndex(([d]) => d === dia) - 1) {
      ultimo.fin = nombre;
      ultimo.hasta += 1;
    } else if (horas) {
      grupos.push({ inicio: nombre, fin: null, horas, hasta: DIAS.findIndex(([d]) => d === dia) });
    }
  });
  const partes = grupos.map((g) => `${g.fin ? `${g.inicio.slice(0, 3)}–${g.fin.slice(0, 3)}` : g.inicio.slice(0, 3)} ${g.horas}`);
  return `${partes.join(' · ')} · ${toleranceMinutes} min de gracia`;
}

function campoHora(id, etiqueta, valor) {
  const input = crear('input', 'campo-tabla');
  input.type = 'time';
  input.id = id;
  input.value = valor.slice(0, 5);
  input.setAttribute('aria-label', etiqueta);
  return input;
}

/** Chip de la columna Estado (los atrasos los calcula el backend). */
const ESTADOS = {
  SOLO_SALIDA: ['chip--neutro', 'Solo salida'],
  SIN_CONTROL: ['chip--neutro', 'Sin control de horario'],
  SIN_HORARIO: ['chip--neutro', 'Sin horario'],
  NO_LABORABLE: ['chip--neutro', 'Día no laborable'],
  FERIADO: ['chip--neutro', 'Feriado'],
  JUSTIFICADO: ['chip--neutro', 'Justificado'],
  A_TIEMPO: ['chip--exito', 'A tiempo'],
  SIN_MARCAR: ['chip--ambar', 'No ha marcado'],
  AUSENTE: ['chip--ambar', 'Ausente'],
  ATRASO: ['chip--ambar', ''],
};

function celda() {
  const td = document.createElement('td');
  td.append(document.createElement('div'));
  return td;
}

const texto = (valor) => crear('td', null, valor);

/** En el celular cada fila es una tarjeta: cada celda lleva el nombre de su columna. */
function etiquetarCeldas(tbody) {
  // Con encabezados en dos filas (grupos), las columnas son: las que ocupan las dos filas y las de la última
  const filas = [...(tbody.closest('table')?.tHead?.rows ?? [])];
  const celdas = filas.length > 1
    ? [...[...filas[0].cells].filter((th) => th.rowSpan > 1), ...filas.at(-1).cells]
    : [...(filas[0]?.cells ?? [])];
  const encabezados = celdas.map((th) => th.dataset.etiqueta ?? th.textContent.trim());
  for (const fila of tbody.rows) {
    [...fila.cells].forEach((td, i) => {
      if (encabezados[i]) td.dataset.etiqueta = encabezados[i];
    });
  }
}

/** Copia el PIN o el enlace al portapapeles y lo confirma en el mismo botón por 2 segundos. */
async function copiar(texto, boton) {
  if (!texto) return;
  let copiado = false;
  try {
    await navigator.clipboard.writeText(texto);
    copiado = true;
  } catch {
    // Sin permiso del navegador: se selecciona el texto para que baste con Ctrl+C
    const seleccion = window.getSelection();
    const rango = document.createRange();
    rango.selectNodeContents(porId(boton.dataset.copiar));
    seleccion.removeAllRanges();
    seleccion.addRange(rango);
  }
  const etiqueta = boton.querySelector('.boton--copiar__texto');
  etiqueta.textContent = copiado ? 'Copiado' : 'Seleccionado: Ctrl+C';
  const estado = boton.parentElement.querySelector('[role="status"]');
  if (estado) estado.textContent = copiado ? 'Copiado al portapapeles' : 'Texto seleccionado: presiona Ctrl+C';
  boton.querySelector('use').setAttribute('href', copiado ? '#i-ok' : '#i-copiar');
  boton.classList.toggle('boton--copiado', copiado);
  clearTimeout(boton.temporizador);
  boton.temporizador = setTimeout(() => {
    etiqueta.textContent = 'Copiar';
    if (estado) estado.textContent = '';
    boton.querySelector('use').setAttribute('href', '#i-copiar');
    boton.classList.remove('boton--copiado');
  }, 2000);
}

/** La tabla ya tiene datos (o falló): deja de verse «Cargando…». */
function listo(idCuerpo) {
  porId(idCuerpo).removeAttribute('aria-busy');
}

/** Una sombra al borde derecho mientras la tabla tenga más columnas a la derecha. */
function vigilarDesborde(caja) {
  const revisar = () => caja.classList.toggle('tabla-caja--mas', caja.scrollLeft + caja.clientWidth < caja.scrollWidth - 2);
  caja.addEventListener('scroll', revisar, { passive: true });
  if (typeof ResizeObserver === 'function') {
    const observador = new ResizeObserver(revisar);
    observador.observe(caja);
    if (caja.firstElementChild) observador.observe(caja.firstElementChild);
  }
  revisar();
}

/** «Domingo 20 de diciembre» → «domingo 20 de diciembre», para usarlo dentro de una frase. */
const enFrase = (texto) => (texto ? texto.charAt(0).toLowerCase() + texto.slice(1) : texto);

const DIA_SEMANA = new Intl.DateTimeFormat('es-EC', { weekday: 'short', timeZone: 'America/Guayaquil' });

/** «04/12/2026» → «jue 04/12/2026» (mediodía en Ecuador: el día sale bien en cualquier zona). */
function conDiaSemana(ddmmaaaa) {
  const [dia, mes, anio] = String(ddmmaaaa).split('/');
  if (!anio) return ddmmaaaa;
  const nombre = DIA_SEMANA.format(new Date(`${anio}-${mes}-${dia}T12:00:00-05:00`)).replace('.', '');
  return `${nombre} ${ddmmaaaa}`;
}

/** Cierra un formulario de «agregar»: se limpia, se esconde y vuelve el botón que lo abre. */
function plegar(form) {
  form.reset();
  form.querySelector('.plegable__cuerpo').hidden = true;
  const abrir = form.querySelector('.plegable__abrir');
  abrir.hidden = false;
  abrir.setAttribute('aria-expanded', 'false');
}

/** Flechas, Inicio y Fin entre pestañas (patrón de pestañas WAI-ARIA). */
function moverEntrePestanas(evento, selector) {
  const visibles = [...evento.currentTarget.querySelectorAll(selector)].filter((p) => !p.hidden);
  const actual = visibles.indexOf(document.activeElement);
  if (actual === -1) return;
  const destino = { ArrowRight: actual + 1, ArrowLeft: actual - 1, Home: 0, End: visibles.length - 1 }[evento.key];
  if (destino === undefined) return;
  evento.preventDefault();
  const pestana = visibles[(destino + visibles.length) % visibles.length];
  pestana.focus();
  pestana.click();
}

/**
 * Cierra un diálogo modal cuando se hace clic en su fondo (fuera de la caja). Solo si el clic empezó y terminó
 * afuera: así seleccionar texto y soltar el mouse fuera de la caja no lo cierra. El fondo (::backdrop) llega como
 * un clic sobre el propio <dialog>, igual que su relleno: por eso se mira si el punto cae fuera de la caja.
 */
function cerrarAlTocarFuera(dialogo, cerrar) {
  const fuera = (evento) => {
    if (evento.target !== dialogo) return false;
    const caja = dialogo.getBoundingClientRect();
    return evento.clientX < caja.left || evento.clientX > caja.right
      || evento.clientY < caja.top || evento.clientY > caja.bottom;
  };
  let empezoFuera = false;
  dialogo.addEventListener('pointerdown', (evento) => { empezoFuera = fuera(evento); });
  dialogo.addEventListener('click', (evento) => {
    if (empezoFuera && fuera(evento)) cerrar();
    empezoFuera = false;
  });
}

/** «2026-12-21» → «21/12/2026» (es una fecha, no un instante: sin zona horaria). */
function fechaDia(iso) {
  const [anio, mes, dia] = iso.split('-');
  return `${dia}/${mes}/${anio}`;
}

function opcion(valor, etiqueta) {
  const o = crear('option', null, etiqueta);
  o.value = String(valor);
  return o;
}

/**
 * La hora y, debajo, desde dónde: «Tablet», o «Celular · a 55 m · Ver mapa» con «Fuera de zona» si corresponde.
 * La precisión del GPS va en el título (al pasar el mouse).
 */
/** «Trabaja desde el 05/01/2027» o «Trabajó del 05/01/2027 al 20/03/2027». */
function textoLaboral({ active, employedSince, leftOn }) {
  if (!employedSince) return 'Sin fecha de ingreso registrada.';
  return active || !leftOn
    ? `Trabaja desde el ${fechaDia(employedSince)}.`
    : `Trabajó del ${fechaDia(employedSince)} al ${fechaDia(leftOn)}.`;
}

/** Rehace las opciones de un select: la primera vacía («Todas»), y conserva el valor elegido si sigue existiendo. */
function llenarOpciones(select, vacia, opciones) {
  const elegido = select.value;
  select.replaceChildren(opcion('', vacia), ...opciones.map(([valor, texto]) => opcion(valor, texto)));
  if (opciones.some(([valor]) => valor === elegido)) select.value = elegido;
}

function marcacion(instante, lugar, conSede) {
  if (!instante) {
    const td = texto('—');
    td.className = 'sin-dato';
    return td;
  }
  const td = celda();
  const caja = td.firstChild;
  caja.className = 'marcacion';
  caja.append(crear('span', 'marcacion__hora', hora(instante)));
  if (lugar) {
    const donde = conSede && lugar.sede && !lugar.otraSede ? `${lugar.origen} · ${lugar.sede}` : lugar.origen;
    const detalle = crear('span', 'marcacion__detalle',
      lugar.distancia ? `${donde} · a ${lugar.distancia}` : donde);
    if (lugar.precision) {
      detalle.title = `Precisión del GPS: ${lugar.precision}`;
    }
    if (lugar.borrada) {
      // Se borró por el plazo del aviso de privacidad: no es lo mismo que haber marcado sin ubicación
      detalle.textContent = lugar.origen === 'Tablet' ? `${donde} · foto borrada por plazo`
        : `${donde} · foto y ubicación borradas por plazo`;
    } else if (lugar.origen !== 'Tablet' && !lugar.mapa) {
      detalle.textContent = `${lugar.origen} · sin ubicación`;
    }
    if (lugar.mapa) {
      const enlace = crear('a', 'marcacion__mapa', 'Ver mapa');
      enlace.href = lugar.mapa;
      enlace.target = '_blank';
      enlace.rel = 'noopener noreferrer';
      detalle.append(' · ', enlace);
    }
    caja.append(detalle);
    const chips = [];
    if (lugar.fueraDeZona) chips.push(crear('span', 'chip chip--ambar', 'Fuera de zona'));
    if (lugar.otraSede) chips.push(crear('span', 'chip chip--ambar', `Otra sede: ${lugar.sede}`));
    if (lugar.teletrabajo) chips.push(crear('span', 'chip chip--neutro', 'Teletrabajo'));
    if (chips.length) {
      const fila = crear('span', 'marcacion__chips');
      fila.append(...chips);
      caja.append(fila);
    }
  }
  return td;
}

/** Por qué falló la ubicación (códigos de GeolocationPositionError). */
const MOTIVOS_UBICACION = {
  1: 'No hay permiso para la ubicación: revisa el permiso del sitio (candado junto a la dirección); si no te lo pregunta, lo bloquea el servidor (cabecera Permissions-Policy).',
  2: 'No se pudo determinar la ubicación: revisa que la localización del equipo esté activada.',
  3: 'La ubicación tardó demasiado.',
};

/** Seis decimales (~11 cm), lo mismo que guarda la base. */
const redondear = (grados) => Math.round(grados * 1e6) / 1e6;
