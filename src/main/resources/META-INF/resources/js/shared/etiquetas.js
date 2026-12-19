/**
 * Nombres que el panel de RR. HH. y la app del empleado muestran igual: los dos ven lo mismo, con las mismas palabras.
 * Las claves son las del servidor.
 */

/** Por qué se corrige una marcación. */
export const MOTIVOS_CORRECCION = {
  OLVIDO: 'Olvidó marcar',
  FALLA_SISTEMA: 'Falla del sistema o del internet',
  MARCO_POR_ERROR: 'Marcó por error',
  OTRO: 'Otro',
};

/** Tipos de permiso (justificaciones). */
export const TIPOS_PERMISO = {
  VACACIONES: 'Vacaciones',
  PERMISO_MEDICO: 'Permiso médico',
  CALAMIDAD: 'Calamidad doméstica',
  MATERNIDAD: 'Licencia por maternidad',
  PATERNIDAD: 'Licencia por paternidad',
  OTRO: 'Otro',
};

/** Desde dónde se hizo una marca. */
const ORIGENES = { TABLET: 'Tablet', DESK: 'Celular', REMOTE: 'App, sin QR', MANUAL: 'Manual' };
export const nombreOrigen = (origen) => ORIGENES[origen] ?? 'Tablet';
