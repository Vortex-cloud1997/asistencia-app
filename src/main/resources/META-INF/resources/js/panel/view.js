import { aviso, crear, mostrarSolo, porId } from '../shared/dom.js';
import { fechaCorta, hora } from '../shared/tiempo.js';
import { DIAS, ROLES, urlFoto } from './model.js';

const VISTAS = ['cargando', 'ingreso', 'panel'];

/** Vista del panel: DOM, diálogos y descargas. No decide nada ni llama a la API. */
export class PanelView {
  /** Miniaturas ya descargadas: se reutilizan en cada refresco y se olvidan al salir. */
  miniaturas = new Map();
  manejadorAccion = () => {};
  manejadorAccionAdministradora = () => {};
  manejadorAccionSede = () => {};
  manejadorQuitarTeletrabajo = () => {};
  manejadorCancelarHorario = () => {};
  /** La sede que se está editando (null = sede nueva). */
  sedeEditada = null;
  /** Mapa de Leaflet (se crea la primera vez que se muestra) y la ubicación elegida en él. */
  mapa = null;
  marcador = null;
  circulo = null;
  punto = null;   // { lat, lng } o null mientras no elija

  constructor() {
    // Interacciones solo visuales: no pasan por el presentador
    porId('cerrar-pin').addEventListener('click', () => this.ocultarPin());
    porId('cerrar-enlace').addEventListener('click', () => this.ocultarEnlace());
    // Mostrar el mapa, mover el radio y «usar mi ubicación» solo cambian la pantalla: no pasan por el presentador
    porId('sede-con-ubicacion').addEventListener('change',
      () => this.#mostrarBloqueEscritorio(porId('sede-con-ubicacion').checked));
    porId('cancelar-sede').addEventListener('click', () => this.cerrarEditorSede());
    porId('radio').addEventListener('input', () => this.#actualizarRadio());
    porId('mi-ubicacion').addEventListener('click', () => this.#usarMiUbicacion());
    porId('cerrar-fotos').addEventListener('click', () => porId('dialogo-fotos').close());
    porId('cerrar-teletrabajo').addEventListener('click', () => porId('dialogo-teletrabajo').close());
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
      pestana.addEventListener('click', () => manejador(pestana.dataset.seccion));
    }
  }

  alCambiarFecha(manejador) {
    porId('fecha').addEventListener('change', () => manejador());
  }

  alExportar(manejador) {
    porId('exportar').addEventListener('click', () => manejador());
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
      });
    });
  }

  /** accion: 'restablecer-pin' | 'dar-de-baja' | 'reactivar' */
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

  alAgregarSede(manejador) {
    porId('agregar-sede').addEventListener('click', () => manejador());
  }

  /** accion: 'editar' | 'desactivar' | 'reactivar' */
  alAccionSede(manejador) {
    this.manejadorAccionSede = manejador;
  }

  /** Al guardar la sede: el nombre, si tiene ubicación, el punto del mapa y el radio. */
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
      });
    });
  }

  confirmar(mensaje) {
    return confirm(mensaje);
  }

  // ---------- Sesión ----------
  mostrarSubtitulo(texto) {
    porId('subtitulo').textContent = texto;
  }

  mostrarIngreso(mensaje) {
    aviso(porId('error-ingreso'), mensaje);
    mostrarSolo(VISTAS, 'ingreso');
    porId('correo').focus();
  }

  mostrarErrorIngreso(mensaje) {
    aviso(porId('error-ingreso'), mensaje);
  }

  limpiarContrasena() {
    porId('contrasena').value = '';
  }

  mostrarPanel({ empresa, administradora, fecha }) {
    porId('empresa').textContent = empresa;
    porId('marca').textContent = empresa.charAt(0).toUpperCase();
    porId('administradora').textContent = administradora;
    porId('fecha').value = fecha;
    mostrarSolo(VISTAS, 'panel');
  }

  /** Oculta lo que el rol no permite. Es comodidad: el servidor valida cada acción de todas formas. */
  aplicarPermisos({ altaEmpleados, administradoras, configuracion, historial }) {
    porId('form-empleado').hidden = !altaEmpleados;
    porId('pestana-administradoras').hidden = !administradoras;
    porId('pestana-configuracion').hidden = !configuracion;
    porId('pestana-historial').hidden = !historial;
  }

  activarSeccion(seccion) {
    for (const pestana of document.querySelectorAll('.pestana')) {
      const activa = pestana.dataset.seccion === seccion;
      pestana.setAttribute('aria-selected', String(activa));
      porId(`seccion-${pestana.dataset.seccion}`).hidden = !activa;
    }
  }

  // ---------- Asistencia del día ----------
  fecha() {
    return porId('fecha').value;
  }

  vaciarReporte() {
    porId('filas').replaceChildren();
  }

  /**
   * mostrar.fueraDeZona: la tarjeta «Fuera de zona» (modo escritorio, o si hay alguna).
   * mostrar.sedes: con varias sedes, debajo de cada hora va también la sede donde se marcó.
   */
  pintarReporte(filas, { presentes, aTiempo, atrasos, salieron, fueraDeZona }, mostrar = {}) {
    porId('filas').replaceChildren(...filas.map((f) => this.#filaReporte(f, Boolean(mostrar.sedes))));
    porId('vacio').hidden = filas.length > 0;
    porId('k-presentes').textContent = presentes;
    porId('k-a-tiempo').textContent = aTiempo;
    porId('k-atrasos').textContent = atrasos;
    porId('k-salieron').textContent = salieron;
    porId('caja-fuera').hidden = !mostrar.fueraDeZona;
    porId('k-fuera').textContent = fueraDeZona;
  }

  mostrarErrorReporte(mensaje) {
    aviso(porId('error'), mensaje);
  }

  /** El BOM al inicio hace que Excel lea bien las tildes. */
  descargarCsv(contenido, nombreArchivo) {
    const enlace = document.createElement('a');
    enlace.href = URL.createObjectURL(new Blob(['﻿' + contenido], { type: 'text/csv;charset=utf-8' }));
    enlace.download = nombreArchivo;
    enlace.click();
    URL.revokeObjectURL(enlace.href);
  }

  #filaReporte({ nombre, iniciales, entrada, salida, atraso, estado, fotoEntrada, fotoSalida, lugarEntrada, lugarSalida },
    conSede) {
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
    celdaEstado.firstChild.append(crear('span', `chip ${clase}`, estado === 'ATRASO' ? `Atraso ${atraso} min` : etiqueta));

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
      const img = crear('img');
      img.src = urlFoto(marcacionId);
      img.loading = 'lazy';
      img.alt = `Foto de ${nombre}`;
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
  /** permitidas: { restablecerPin, bajaYReactivar } según el rol. */
  pintarEmpleados(empleados, permitidas) {
    porId('filas-empleados').replaceChildren(...empleados.map((e) => this.#filaEmpleado(e, permitidas)));
    porId('vacio-empleados').hidden = empleados.length > 0;
  }

  mostrarErrorEmpleados(mensaje) {
    aviso(porId('error-empleados'), mensaje);
  }

  reiniciarFormEmpleado() {
    porId('form-empleado').reset();
  }

  mostrarPin(titulo, pin) {
    porId('titulo-pin').textContent = titulo;
    porId('pin-temporal').textContent = pin;
    porId('aviso-pin').hidden = false;
    porId('error-empleados').hidden = true;
  }

  ocultarPin() {
    porId('pin-temporal').textContent = '';   // que no quede en pantalla
    porId('aviso-pin').hidden = true;
  }

  /** El alta propone la forma de marcar por defecto de la empresa. */
  prepararAltaModo(modo) {
    porId('nuevo-modo').value = modo;
  }

  /** Las sedes activas para el alta; con una sola, el campo no se muestra (va a la principal). */
  prepararAltaSedes(sedes) {
    porId('campo-sede-empleado').hidden = sedes.length < 2;
    porId('nueva-sede').replaceChildren(...sedes.map((s) => opcion(s.id, s.name)));
  }

  // ---------- Teletrabajo ----------
  /** puedeCambiar: la ADMIN agrega y quita; los demás solo ven. */
  mostrarTeletrabajo(empleado, periodos, puedeCambiar, hoy) {
    porId('titulo-teletrabajo').textContent = `Teletrabajo de ${empleado.name}`;
    porId('periodos-teletrabajo').replaceChildren(...periodos.map((p) => {
      const li = crear('li', 'periodos__fila');
      li.append(crear('span', null, p.from === p.to ? fechaDia(p.from) : `Del ${fechaDia(p.from)} al ${fechaDia(p.to)}`));
      if (p.from <= hoy && hoy <= p.to) li.append(' ', crear('span', 'chip chip--exito', 'En curso'));
      if (puedeCambiar) {
        const quitar = crear('button', 'boton boton--secundario', 'Quitar');
        quitar.type = 'button';
        quitar.addEventListener('click', () => this.manejadorQuitarTeletrabajo(p));
        li.append(' ', quitar);
      }
      return li;
    }));
    porId('sin-teletrabajo').hidden = periodos.length > 0;
    porId('form-teletrabajo').hidden = !puedeCambiar;
    porId('teletrabajo-desde').min = hoy;
    porId('teletrabajo-hasta').min = hoy;
    const dialogo = porId('dialogo-teletrabajo');
    if (!dialogo.open) {
      porId('form-teletrabajo').reset();
      this.mostrarErrorTeletrabajo(null);
      dialogo.showModal();
    }
  }

  mostrarErrorTeletrabajo(mensaje) {
    aviso(porId('error-teletrabajo'), mensaje);
  }

  limpiarFormTeletrabajo() {
    porId('form-teletrabajo').reset();
  }

  #filaEmpleado(empleado, { restablecerPin, bajaYReactivar, escritorio, liberarCelular, sedes = [], cambiarSede,
    cambiarModo, teletrabajo, controlHorario }) {
    const { code, name, position, active, pinPending, celularDesde } = empleado;
    const tr = document.createElement('tr');
    const estado = celda();
    estado.firstChild.append(crear('span', active ? 'chip chip--exito' : 'chip chip--neutro', active ? 'Activo' : 'De baja'));
    if (active && pinPending) {
      estado.firstChild.append(' ', crear('span', 'chip chip--ambar', 'PIN por definir'));
    }
    const desdeSuPc = (empleado.punchMode ?? (escritorio ? 'DESK' : 'TABLET')) === 'DESK';
    if (desdeSuPc && active) {
      estado.firstChild.append(' ', celularDesde
        ? crear('span', 'chip chip--neutro', `Celular desde ${fechaCorta(celularDesde)}`)
        : crear('span', 'chip chip--ambar', 'Sin celular'));
    }
    if (active && empleado.remoteWorkUntil) {
      estado.firstChild.append(' ', crear('span', 'chip chip--neutro', `Teletrabajo hasta ${fechaDia(empleado.remoteWorkUntil)}`));
    }
    const controlado = empleado.attendanceControlled !== false;   // un servidor anterior no lo enviaba
    if (active && !controlado) {
      estado.firstChild.append(' ', crear('span', 'chip chip--neutro', 'Sin control de horario'));
    }
    const acciones = celda();
    const botones = [];
    if (active && teletrabajo) botones.push(this.#accion('Teletrabajo', 'teletrabajo', empleado));
    if (active && controlHorario) {
      botones.push(this.#accion(controlado ? 'Quitar control de horario' : 'Con control de horario', 'control-horario',
        empleado));
    }
    if (active && restablecerPin) botones.push(this.#accion('Restablecer PIN', 'restablecer-pin', empleado));
    if (active && liberarCelular && desdeSuPc && celularDesde) botones.push(this.#accion('Liberar celular', 'liberar-celular', empleado));
    if (active && bajaYReactivar) botones.push(this.#accion('Dar de baja', 'dar-de-baja', empleado));
    if (!active && bajaYReactivar) botones.push(this.#accion('Reactivar', 'reactivar', empleado));
    botones.forEach((boton, i) => acciones.firstChild.append(...(i ? [' ', boton] : [boton])));
    if (!botones.length) acciones.firstChild.append('—');
    tr.append(texto(code), texto(name), texto(position ?? '—'), this.#celdaSede(empleado, sedes, cambiarSede && active),
      this.#celdaModo(empleado, desdeSuPc, cambiarModo && active), estado, acciones);
    return tr;
  }

  /** Cómo marca; quien puede cambiarlo ve un selector. */
  #celdaModo(empleado, desdeSuPc, editable) {
    if (!editable) {
      return texto(desdeSuPc ? 'Desde su PC' : 'Con la tablet');
    }
    const td = celda();
    const selector = crear('select', 'selector-sede');
    selector.setAttribute('aria-label', `Cómo marca ${empleado.name}`);
    selector.append(opcion('TABLET', 'Con la tablet'), opcion('DESK', 'Desde su PC'));
    selector.value = desdeSuPc ? 'DESK' : 'TABLET';
    selector.addEventListener('change', () => this.manejadorAccion('cambiar-modo', { ...empleado, punchMode: selector.value }));
    td.firstChild.append(selector);
    return td;
  }

  /** Su sede; quien puede cambiarla ve un selector con las sedes activas. */
  #celdaSede(empleado, sedes, editable) {
    if (!editable) {
      return texto(empleado.sede ?? '—');
    }
    const td = celda();
    const selector = crear('select', 'selector-sede');
    selector.setAttribute('aria-label', `Sede de ${empleado.name}`);
    selector.append(...sedes.map((s) => opcion(s.id, s.name)));
    selector.value = String(empleado.siteId);
    selector.addEventListener('change', () =>
      this.manejadorAccion('cambiar-sede', { ...empleado, siteId: Number(selector.value) }));
    td.firstChild.append(selector);
    return td;
  }

  #accion(etiqueta, accion, empleado) {
    const boton = crear('button', 'boton boton--secundario', etiqueta);
    boton.type = 'button';
    boton.addEventListener('click', () => this.manejadorAccion(accion, empleado));
    return boton;
  }

  // ---------- Administradoras ----------
  /** Su propia fila no tiene acciones: nadie cambia su rol ni se da de baja. */
  pintarAdministradoras(administradoras, miCorreo) {
    porId('filas-administradoras').replaceChildren(
      ...administradoras.map((a) => this.#filaAdministradora(a, a.email === miCorreo)));
  }

  mostrarErrorAdministradoras(mensaje) {
    aviso(porId('error-administradoras'), mensaje);
  }

  reiniciarFormAdministradora() {
    porId('form-administradora').reset();
  }

  mostrarEnlace(titulo, enlace) {
    porId('titulo-enlace').textContent = titulo;
    porId('enlace-acceso').textContent = enlace;
    porId('aviso-enlace').hidden = false;
    porId('error-administradoras').hidden = true;
  }

  ocultarEnlace() {
    porId('enlace-acceso').textContent = '';   // que no quede en pantalla
    porId('aviso-enlace').hidden = true;
  }

  #filaAdministradora(administradora, esElla) {
    const { name, email, role, active, activated } = administradora;
    const tr = document.createElement('tr');

    const rol = celda();
    if (esElla || !active) {
      rol.firstChild.append(crear('span', null, ROLES[role] ?? role));
    } else {
      const selector = crear('select');
      selector.setAttribute('aria-label', `Rol de ${name}`);
      for (const [valor, etiqueta] of Object.entries(ROLES)) {
        const opcion = crear('option', null, etiqueta);
        opcion.value = valor;
        opcion.selected = valor === role;
        selector.append(opcion);
      }
      selector.addEventListener('change', () => this.manejadorAccionAdministradora('rol', administradora, selector.value));
      rol.firstChild.append(selector);
    }

    const estado = celda();
    if (!active) {
      estado.firstChild.append(crear('span', 'chip chip--neutro', 'De baja'));
    } else if (!activated) {
      estado.firstChild.append(crear('span', 'chip chip--ambar', 'Sin activar'));
    } else {
      estado.firstChild.append(crear('span', 'chip chip--exito', 'Activa'));
    }
    if (esElla) {
      estado.firstChild.append(' ', crear('span', 'chip chip--neutro', 'Tú'));
    }

    const acciones = celda();
    if (!esElla && active) {
      acciones.firstChild.append(
        this.#botonAdministradora(activated ? 'Restablecer contraseña' : 'Reenviar enlace', 'enlace', administradora),
        ' ',
        this.#botonAdministradora('Dar de baja', 'baja', administradora));
    } else {
      acciones.firstChild.append('—');
    }

    tr.append(texto(name), texto(email), rol, estado, acciones);
    return tr;
  }

  #botonAdministradora(etiqueta, accion, administradora) {
    const boton = crear('button', 'boton boton--secundario', etiqueta);
    boton.type = 'button';
    boton.addEventListener('click', () => this.manejadorAccionAdministradora(accion, administradora));
    return boton;
  }

  // ---------- Reglas de marcación ----------
  mostrarReglas({ minIntervalSeconds, maxWorkdayHours, outOfZone, validateNetwork, byDefault }) {
    porId('regla-intervalo').value = minIntervalSeconds;
    porId('regla-jornada').value = maxWorkdayHours;
    porId('regla-fuera-de-zona').value = outOfZone;
    porId('regla-validar-red').checked = validateNetwork;
    porId('reglas-por-defecto').hidden = !byDefault;
  }

  mostrarErrorReglas(mensaje) {
    aviso(porId('error-reglas'), mensaje);
  }

  mostrarExitoReglas(mensaje) {
    aviso(porId('exito-reglas'), mensaje);
  }

  // ---------- Horario de la empresa ----------
  /**
   * current: el que rige hoy (o null); upcoming: los programados. El formulario parte del último programado o del
   * actual; si no hay ninguno, de lunes a viernes 08:00–17:00 (una sugerencia: no rige hasta que se guarde).
   */
  mostrarHorario({ current, upcoming, today }) {
    porId('horario-actual').textContent = current
      ? `Rige desde el ${fechaDia(current.from)}: ${resumenHorario(current)}.`
      : 'Tu empresa aún no tiene horario: el reporte no muestra atrasos hasta que lo guardes.';
    porId('horarios-programados').replaceChildren(...upcoming.map((h) => {
      const li = crear('li', 'periodos__fila');
      li.append(crear('span', null, `Desde el ${fechaDia(h.from)}: ${resumenHorario(h)}`), ' ',
        crear('span', 'chip chip--neutro', 'Programado'), ' ');
      const cancelar = crear('button', 'boton boton--secundario', 'Cancelar');
      cancelar.type = 'button';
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
      const activar = () => { entrada.disabled = !trabaja.checked; salida.disabled = !trabaja.checked; };
      trabaja.addEventListener('change', activar);   // solo visual
      activar();
      const conInput = (input) => { const td = celda(); td.firstChild.append(input); return td; };
      tr.append(texto(nombre), conInput(trabaja), conInput(entrada), conInput(salida));
      return tr;
    }));
  }

  mostrarErrorHorario(mensaje) {
    aviso(porId('error-horario'), mensaje);
  }

  mostrarExitoHorario(mensaje) {
    aviso(porId('exito-horario'), mensaje);
  }

  // ---------- Historial de cambios ----------
  /** entradas: ya descritas ({ fecha, quien, accion, detalles }). agregar: «Ver más» suma filas al final. */
  pintarHistorial(entradas, { agregar = false, hayMas = false } = {}) {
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
    porId('historial-vacio').hidden = agregar || entradas.length > 0;
    porId('ver-mas-historial').hidden = !hayMas;
  }

  mostrarErrorHistorial(mensaje) {
    aviso(porId('error-historial'), mensaje);
  }

  // ---------- Configuración: modo de marcación y sedes ----------
  mostrarConfiguracion({ punchMode }) {
    for (const opcion of document.querySelectorAll('input[name="modo"]')) {
      opcion.checked = opcion.value === punchMode;
    }
  }

  pintarSedes(sedes) {
    porId('filas-sedes').replaceChildren(...sedes.map((sede) => this.#filaSede(sede)));
  }

  mostrarErrorSedes(mensaje) {
    aviso(porId('error-sedes'), mensaje);
  }

  mostrarErrorSede(mensaje) {
    aviso(porId('error-sede'), mensaje);
  }

  /** sede null = agregar una nueva. */
  abrirEditorSede(sede) {
    this.sedeEditada = sede;
    porId('titulo-editor-sede').textContent = sede ? `Editar «${sede.name}»` : 'Agregar sede';
    porId('nombre-sede').value = sede?.name ?? '';
    const conUbicacion = !sede || sede.latitude != null;
    porId('sede-con-ubicacion').checked = conUbicacion;
    porId('radio').value = sede?.radiusM ?? 150;
    this.punto = sede?.latitude != null ? { lat: sede.latitude, lng: sede.longitude } : null;
    this.mostrarErrorSede(null);
    porId('form-sede').hidden = false;
    this.#mostrarBloqueEscritorio(conUbicacion);
    porId('form-sede').scrollIntoView({ behavior: 'smooth', block: 'start' });
    porId('nombre-sede').focus({ preventScroll: true });
  }

  cerrarEditorSede() {
    this.sedeEditada = null;
    porId('form-sede').hidden = true;
  }

  #filaSede(sede) {
    const { name, main, active, latitude, radiusM } = sede;
    const tr = document.createElement('tr');
    const nombre = celda();
    nombre.firstChild.append(name);
    if (main) nombre.firstChild.append(' ', crear('span', 'chip chip--neutro', 'Principal'));
    const estado = celda();
    estado.firstChild.append(crear('span', active ? 'chip chip--exito' : 'chip chip--neutro', active ? 'Activa' : 'Desactivada'));
    const acciones = celda();
    const botones = [this.#botonSede('Editar', 'editar', sede)];
    if (active && !main) botones.push(this.#botonSede('Desactivar', 'desactivar', sede));
    if (!active) botones.push(this.#botonSede('Reactivar', 'reactivar', sede));
    botones.forEach((boton, i) => acciones.firstChild.append(...(i ? [' ', boton] : [boton])));
    tr.append(nombre, texto(latitude != null ? `Radio ${radiusM} m` : 'Sin ubicación (solo tablets)'), estado, acciones);
    return tr;
  }

  #botonSede(etiqueta, accion, sede) {
    const boton = crear('button', 'boton boton--secundario', etiqueta);
    boton.type = 'button';
    boton.addEventListener('click', () => this.manejadorAccionSede(accion, sede));
    return boton;
  }

  mostrarErrorConfiguracion(mensaje) {
    aviso(porId('error-configuracion'), mensaje);
  }

  mostrarExitoConfiguracion(mensaje) {
    aviso(porId('exito-configuracion'), mensaje);
  }

  #mostrarBloqueEscritorio(visible) {
    porId('bloque-escritorio').hidden = !visible;
    if (!visible) {
      return;
    }
    this.#prepararMapa();
    this.mapa.invalidateSize();   // Leaflet mide el contenedor: hay que avisarle después de mostrarlo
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
      porId('coordenadas').textContent = 'Todavía no eligió la ubicación.';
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
    porId('coordenadas').textContent = `${this.punto.lat}, ${this.punto.lng}`;
  }

  #actualizarRadio() {
    this.#pintarPunto();
  }

  #usarMiUbicacion() {
    if (!navigator.geolocation) {
      this.mostrarErrorConfiguracion('Este navegador no puede dar tu ubicación. Toca el mapa para elegirla.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        this.mostrarErrorConfiguracion(null);
        this.#elegir({ lat: coords.latitude, lng: coords.longitude });
        this.mapa.setView([this.punto.lat, this.punto.lng], 17);
      },
      (error) => this.mostrarErrorConfiguracion(`${MOTIVOS_UBICACION[error.code] ?? 'No se pudo obtener tu ubicación.'} `
        + 'También puedes tocar el mapa para elegirla.'),
      { enableHighAccuracy: true, timeout: 10_000 },
    );
  }
}

/** «L–V 08:00–17:00 · S 08:00–12:00 · tolerancia 5 min» (días seguidos con las mismas horas se agrupan). */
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
  const texto = grupos.map((g) => `${g.fin ? `${g.inicio.slice(0, 3)}–${g.fin.slice(0, 3)}` : g.inicio.slice(0, 3)} ${g.horas}`);
  return `${texto.join(' · ')} · tolerancia ${toleranceMinutes} min`;
}

function campoHora(id, etiqueta, valor) {
  const input = crear('input');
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
  A_TIEMPO: ['chip--exito', 'A tiempo'],
  ATRASO: ['chip--ambar', ''],
};

function celda() {
  const td = document.createElement('td');
  td.append(document.createElement('div'));
  return td;
}

const texto = (valor) => crear('td', null, valor);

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
function marcacion(instante, lugar, conSede) {
  if (!instante) {
    return texto('—');
  }
  const td = celda();
  const caja = td.firstChild;
  caja.className = 'marcacion';
  caja.append(crear('span', 'marcacion__hora', hora(instante)));
  if (lugar) {
    const donde = conSede && lugar.sede && !lugar.otraSede ? `${lugar.origen} · ${lugar.sede}` : lugar.origen;
    const detalle = crear('span', 'marcacion__detalle silencioso',
      lugar.distancia ? `${donde} · a ${lugar.distancia}` : donde);
    if (lugar.precision) {
      detalle.title = `Precisión del GPS: ${lugar.precision}`;
    }
    if (lugar.origen !== 'Tablet' && !lugar.mapa) {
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
    if (lugar.fueraDeZona) {
      caja.append(crear('span', 'chip chip--ambar', 'Fuera de zona'));
    }
    if (lugar.otraSede) {
      caja.append(crear('span', 'chip chip--ambar', `Otra sede: ${lugar.sede}`));
    }
    if (lugar.teletrabajo) {
      caja.append(crear('span', 'chip chip--neutro', 'Teletrabajo'));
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
