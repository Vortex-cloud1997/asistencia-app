/**
 * localStorage que nunca falla: con el almacenamiento bloqueado (modo privado, permisos) devuelve null
 * y la app sigue, solo que sin recordar.
 */

export function leer(clave) {
  try {
    return localStorage.getItem(clave);
  } catch {
    return null;
  }
}

/** null borra la clave. */
export function guardar(clave, valor) {
  try {
    if (valor === null || valor === undefined) {
      localStorage.removeItem(clave);
    } else {
      localStorage.setItem(clave, valor);
    }
  } catch {
    // almacenamiento no disponible: se sigue sin recordar
  }
}
