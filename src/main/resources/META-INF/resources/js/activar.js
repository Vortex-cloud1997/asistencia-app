import { api } from './shared/api.js';

const MINIMO = 10;
const $ = (id) => document.getElementById(id);

// El token va después de «#»: el navegador no lo envía al servidor. Se quita de la barra de direcciones.
const token = location.hash.slice(1);
history.replaceState(null, '', location.pathname);

function error(mensaje) {
  $('error').textContent = mensaje;
  $('error').hidden = false;
}

async function guardar(evento) {
  evento.preventDefault();
  const contrasena = $('contrasena').value;
  if (contrasena.length < MINIMO) {
    error(`La contraseña debe tener al menos ${MINIMO} caracteres.`);
    return;
  }
  if (contrasena !== $('confirmacion').value) {
    error('Las contraseñas no coinciden.');
    return;
  }
  try {
    await api('api/admin/activate', { cuerpo: { token, password: contrasena } });
    $('vista-formulario').hidden = true;
    $('vista-lista').hidden = false;
  } catch (e) {
    error(e.mensaje);
  }
}

if (!token) {
  error('El enlace no es válido o ya venció. Pide uno nuevo.');
  $('form-activar').querySelector('button').disabled = true;
}
$('form-activar').addEventListener('submit', guardar);
