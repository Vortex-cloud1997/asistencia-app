import { aviso, crear, mostrarSolo, porId } from '../shared/dom.js';
import { hora } from '../shared/tiempo.js';
import { urlFoto } from './model.js';

const VISTAS = ['cargando', 'ingreso', 'panel'];

/** Vista del panel: DOM, diálogos y descargas. No decide nada ni llama a la API. */
export class PanelView {
  /** Miniaturas ya descargadas: se reutilizan en cada refresco y se olvidan al salir. */
  miniaturas = new Map();
  manejadorAccion = () => {};

  constructor() {
    // Interacciones solo visuales: no pasan por el presentador
    porId('cerrar-pin').addEventListener('click', () => this.ocultarPin());
    porId('cerrar-fotos').addEventListener('click', () => porId('dialogo-fotos').close());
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
      });
    });
  }

  /** accion: 'restablecer-pin' | 'dar-de-baja' | 'reactivar' */
  alAccionEmpleado(manejador) {
    this.manejadorAccion = manejador;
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

  pintarReporte(filas, { presentes, aTiempo, atrasos, salieron }) {
    porId('filas').replaceChildren(...filas.map((f) => this.#filaReporte(f)));
    porId('vacio').hidden = filas.length > 0;
    porId('k-presentes').textContent = presentes;
    porId('k-a-tiempo').textContent = aTiempo;
    porId('k-atrasos').textContent = atrasos;
    porId('k-salieron').textContent = salieron;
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

  #filaReporte({ nombre, iniciales, entrada, salida, atraso, fotoEntrada, fotoSalida }) {
    const tr = document.createElement('tr');
    const persona = celda();
    persona.firstChild.className = 'persona';
    const retrato = fotoEntrada ?? fotoSalida;
    persona.firstChild.append(
      retrato
        ? this.#miniatura(retrato, nombre, () => this.#verFotos(nombre, fotoEntrada, fotoSalida))
        : crear('span', 'avatar', iniciales),
      crear('span', null, nombre));

    const estado = celda();
    if (atraso === null) {
      estado.firstChild.append(crear('span', 'chip chip--neutro', 'Solo salida'));
    } else if (atraso > 0) {
      estado.firstChild.append(crear('span', 'chip chip--ambar', `Atraso ${atraso} min`));
    } else {
      estado.firstChild.append(crear('span', 'chip chip--exito', 'A tiempo'));
    }

    tr.append(persona, texto(entrada ? hora(entrada) : '—'), texto(salida ? hora(salida) : '—'), estado);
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
  pintarEmpleados(empleados) {
    porId('filas-empleados').replaceChildren(...empleados.map((e) => this.#filaEmpleado(e)));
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

  #filaEmpleado(empleado) {
    const { code, name, position, active, pinPending } = empleado;
    const tr = document.createElement('tr');
    const estado = celda();
    estado.firstChild.append(crear('span', active ? 'chip chip--exito' : 'chip chip--neutro', active ? 'Activo' : 'De baja'));
    if (active && pinPending) {
      estado.firstChild.append(' ', crear('span', 'chip chip--ambar', 'PIN por definir'));
    }
    const acciones = celda();
    if (active) {
      acciones.firstChild.append(
        this.#accion('Restablecer PIN', 'restablecer-pin', empleado),
        ' ',
        this.#accion('Dar de baja', 'dar-de-baja', empleado));
    } else {
      acciones.firstChild.append(this.#accion('Reactivar', 'reactivar', empleado));
    }
    tr.append(texto(code), texto(name), texto(position ?? '—'), estado, acciones);
    return tr;
  }

  #accion(etiqueta, accion, empleado) {
    const boton = crear('button', 'boton boton--secundario', etiqueta);
    boton.type = 'button';
    boton.addEventListener('click', () => this.manejadorAccion(accion, empleado));
    return boton;
  }
}

function celda() {
  const td = document.createElement('td');
  td.append(document.createElement('div'));
  return td;
}

const texto = (valor) => crear('td', null, valor);
