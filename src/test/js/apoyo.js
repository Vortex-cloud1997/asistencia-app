/**
 * Apoyo para probar presentadores con node:test, sin navegador.
 * vistaFalsa() registra cada llamada: { metodo, args }. Los métodos «al…» guardan el manejador
 * para dispararlo desde la prueba con vista.disparar('alGuardar', ...args).
 * respuestas: lo que devuelve cada método, p. ej. { confirmar: true }.
 */
export function vistaFalsa(respuestas = {}) {
  const llamadas = [];
  const manejadores = {};
  return new Proxy({}, {
    get(_, nombre) {
      if (nombre === 'llamadas') return llamadas;
      if (nombre === 'disparar') return (evento, ...args) => manejadores[evento](...args);
      if (nombre === 'ultima') return (metodo) => llamadas.filter((l) => l.metodo === metodo).at(-1);
      if (nombre === 'then') return undefined;   // no es una promesa
      return (...args) => {
        if (String(nombre).startsWith('al')) manejadores[nombre] = args[0];
        llamadas.push({ metodo: nombre, args });
        return respuestas[nombre];
      };
    },
  });
}

/** Error como el que lanza shared/api.js. */
export function errorApi(estado, motivo, mensaje) {
  return Object.assign(new Error(mensaje), { estado, motivo, mensaje });
}
