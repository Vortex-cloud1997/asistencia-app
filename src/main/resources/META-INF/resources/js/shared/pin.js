/** Regla del PIN propio, igual en el celular y en la PC. Devuelve el problema, o null (el servidor valida el resto). */
export function problemaDePin(pin, confirmacion) {
  if (!/^\d{4}$/.test(pin)) {
    return 'El PIN debe tener 4 dígitos.';
  }
  if (pin !== confirmacion) {
    return 'Los PIN no coinciden.';
  }
  return null;
}
