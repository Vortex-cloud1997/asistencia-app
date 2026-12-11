/**
 * Utilidades del DOM para las vistas. Solo las vistas tocan el DOM.
 * Regla: el texto siempre con textContent, nunca innerHTML (evita inyección de HTML).
 */

/** Atajo de document.getElementById. */
export const porId = (id, raiz = document) => raiz.getElementById(id);

/** Crea un elemento con clase y texto opcionales. */
export function crear(etiqueta, clase, texto) {
  const elemento = document.createElement(etiqueta);
  if (clase) {
    elemento.className = clase;
  }
  if (texto !== undefined && texto !== null) {
    elemento.textContent = texto;
  }
  return elemento;
}

/** Muestra solo la vista indicada: «vista-<nombre>» para cada nombre de la lista. */
export function mostrarSolo(vistas, activa, raiz = document) {
  for (const vista of vistas) {
    porId(`vista-${vista}`, raiz).hidden = vista !== activa;
  }
}

/** Muestra un aviso con texto, o lo oculta si no hay mensaje. */
export function aviso(elemento, mensaje) {
  elemento.textContent = mensaje ?? '';
  elemento.hidden = !mensaje;
}
