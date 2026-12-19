import { ESPERA_INGRESO_MS, api } from '../shared/api.js';
import { coincide } from './reporte.js';
import { MOTIVOS_CORRECCION, TIPOS_PERMISO } from '../shared/etiquetas.js';

// El panel y la app del empleado usan las mismas palabras
export { MOTIVOS_CORRECCION, TIPOS_PERMISO };

/** Llamadas del panel a la API. La empresa sale siempre de la sesión del servidor, nunca del enlace. */
export class PanelModel {
  constructor(llamar = api) {
    this.llamar = llamar;
  }

  // Sesión
  perfil() { return this.llamar('api/admin/me', { metodo: 'GET' }); }
  ingresar(correo, contrasena) {
    return this.llamar('api/admin/login', { cuerpo: { email: correo, password: contrasena }, esperaMs: ESPERA_INGRESO_MS });
  }
  salir() { return this.llamar('api/admin/logout'); }

  // Asistencia
  reporte(fecha) { return this.llamar(`api/admin/daily-report?date=${fecha}`, { metodo: 'GET' }); }
  /** Calculados en el backend con el horario que regía ese día. */
  atrasos(fecha) { return this.llamar(`api/admin/lateness?date=${fecha}`, { metodo: 'GET' }); }
  /** Por empleado, en un período (hasta 62 días): para la nómina. */
  resumenPeriodo(desde, hasta) {
    return this.llamar(`api/admin/attendance-summary?from=${desde}&to=${hasta}`, { metodo: 'GET' });
  }

  /** Una por una, tal cual (hasta 92 días); empleado y sede opcionales. */
  marcaciones({ desde, hasta, empleadoId = null, sedeId = null }) {
    const filtros = new URLSearchParams({ from: desde, to: hasta });
    if (empleadoId) filtros.set('employeeId', empleadoId);
    if (sedeId) filtros.set('siteId', sedeId);
    return this.llamar(`api/admin/punches?${filtros}`, { metodo: 'GET' });
  }

  // Empleados
  empleados() { return this.llamar('api/admin/employees', { metodo: 'GET' }); }
  /** ingreso: su primer día (AAAA-MM-DD); sin él, el servidor usa hoy. */
  crearEmpleado({ codigo, nombre, cargo, sede = null, modo = null, ingreso = null }) {
    return this.llamar('api/admin/employees', {
      cuerpo: { code: codigo, name: nombre, position: cargo, siteId: sede, punchMode: modo, startDate: ingreso || null },
    });
  }
  /** Sus períodos en la empresa: [{ from, to }], to null si sigue trabajando. */
  historialLaboral(id) { return this.llamar(`api/admin/employees/${id}/employment-periods`, { metodo: 'GET' }); }
  /** Corrige las fechas de un período (hasta: null si sigue abierto). Responde el historial corregido. */
  corregirPeriodo(id, periodoId, { desde, hasta = null }) {
    return this.llamar(`api/admin/employees/${id}/employment-periods/${periodoId}`,
      { metodo: 'PUT', cuerpo: { from: desde, to: hasta } });
  }
  // Teletrabajo (verlo: quien ve empleados; registrarlo y quitarlo: rol ADMIN)
  teletrabajo(empleadoId) { return this.llamar(`api/admin/remote-work?employeeId=${empleadoId}`, { metodo: 'GET' }); }
  agregarTeletrabajo(empleadoId, { desde, hasta }) {
    return this.llamar('api/admin/remote-work', { cuerpo: { employeeId: empleadoId, from: desde, to: hasta } });
  }
  quitarTeletrabajo(id) { return this.llamar(`api/admin/remote-work/${id}`, { metodo: 'DELETE' }); }
  cambiarModo(id, modo) { return this.llamar(`api/admin/employees/${id}/punch-mode`, { cuerpo: { punchMode: modo } }); }
  cambiarSede(id, sede) { return this.llamar(`api/admin/employees/${id}/site`, { cuerpo: { siteId: sede } }); }
  restablecerPin(id) { return this.llamar(`api/admin/employees/${id}/reset-pin`); }
  /** fecha: su último día de trabajo. */
  darDeBaja(id, fecha) { return this.llamar(`api/admin/employees/${id}/deactivate${conFecha(fecha)}`); }
  /** fecha: su primer día de vuelta. */
  reactivar(id, fecha) { return this.llamar(`api/admin/employees/${id}/reactivate${conFecha(fecha)}`); }

  // Celulares registrados (modo escritorio)
  celulares() { return this.llamar('api/admin/mobile-devices', { metodo: 'GET' }); }
  liberarCelular(id) { return this.llamar(`api/admin/mobile-devices/${id}`, { metodo: 'DELETE' }); }

  // Administradoras (solo rol ADMIN)
  administradoras() { return this.llamar('api/admin/administrators', { metodo: 'GET' }); }
  crearAdministradora({ nombre, correo, rol }) {
    return this.llamar('api/admin/administrators', { cuerpo: { name: nombre, email: correo, role: rol } });
  }
  cambiarRol(id, rol) { return this.llamar(`api/admin/administrators/${id}/role`, { cuerpo: { role: rol } }); }
  darDeBajaAdministradora(id) { return this.llamar(`api/admin/administrators/${id}/deactivate`); }
  /** empleadoId: el empleado que es esta misma persona, o null para quitarlo. */
  vincularEmpleado(id, empleadoId) {
    return this.llamar(`api/admin/administrators/${id}/employee`, { cuerpo: { employeeId: empleadoId } });
  }
  nuevoEnlace(id) { return this.llamar(`api/admin/administrators/${id}/access-link`); }

  // Configuración: cómo marca la empresa (solo rol ADMIN)
  ajustesMarcacion() { return this.llamar('api/admin/company/punch-settings', { metodo: 'GET' }); }
  activarEscritorio({ latitud, longitud, radio }) {
    return this.llamar('api/admin/company/desk-settings',
      { metodo: 'PUT', cuerpo: { latitude: latitud, longitude: longitud, radiusM: radio } });
  }
  volverATablet() { return this.llamar('api/admin/company/desk-settings', { metodo: 'DELETE' }); }

  // Aviso de privacidad: lo publica la ADMIN; la ficha muestra qué versión aceptó cada empleado
  aviso() { return this.llamar('api/admin/privacy', { metodo: 'GET' }); }
  vistaPreviaAviso(borrador) {
    return this.llamar('api/admin/privacy/preview', { metodo: 'POST', cuerpo: cuerpoAviso(borrador) });
  }
  publicarAviso(borrador) {
    return this.llamar('api/admin/privacy', { metodo: 'POST', cuerpo: cuerpoAviso(borrador) });
  }
  avisoDeEmpleado(id) { return this.llamar(`api/admin/privacy/employees/${id}`, { metodo: 'GET' }); }

  // Reglas de marcación (solo rol ADMIN) e historial de cambios (todos los roles)
  reglas() { return this.llamar('api/admin/company/rules', { metodo: 'GET' }); }
  guardarReglas({ intervalo, jornada, fueraDeZona, validarRed, version }) {
    return this.llamar('api/admin/company/rules', {
      metodo: 'PUT',
      cuerpo: { minIntervalSeconds: intervalo, maxWorkdayHours: jornada, outOfZone: fueraDeZona,
        validateNetwork: validarRed, version },
    });
  }
  // Horario de la empresa (solo rol ADMIN). dias: [{ dia: 'MONDAY', entrada: '08:00', salida: '17:00' }]
  horario() { return this.llamar('api/admin/company/schedule', { metodo: 'GET' }); }
  guardarHorario({ desde, tolerancia, dias }) {
    return this.llamar('api/admin/company/schedule', {
      cuerpo: { from: desde, toleranceMinutes: tolerancia,
        days: dias.map(({ dia, entrada, salida }) => ({ day: dia, start: entrada, end: salida })) },
    });
  }
  cancelarHorario(id) { return this.llamar(`api/admin/company/schedule/${id}`, { metodo: 'DELETE' }); }
  cambiarControlHorario(id, controlado) {
    return this.llamar(`api/admin/employees/${id}/attendance-control`, { cuerpo: { controlled: controlado } });
  }
  /** filtro: { accion, empleadoId, desde, hasta }, todos opcionales. */
  historial(pagina = 0, filtro = {}) {
    return this.llamar(`api/admin/audit?${consultaHistorial(pagina, filtro)}`, { metodo: 'GET' });
  }

  // Corrección de marcaciones (verlas: quien ve el reporte; corregir: rol ADMIN, mes en curso)
  marcasDelDia(empleadoId, dia) {
    return this.llamar(`api/admin/punch-corrections/day?employeeId=${empleadoId}&date=${dia}`, { metodo: 'GET' });
  }
  agregarMarcaManual(empleadoId, { dia, hora, tipo, motivo, nota }) {
    return this.llamar('api/admin/punch-corrections/manual', {
      cuerpo: { employeeId: empleadoId, date: dia, time: hora, type: tipo, reason: motivo, note: nota?.trim() || null },
    });
  }
  anularMarca(id, { motivo, nota = null }) {
    return this.llamar('api/admin/punch-corrections/annulments', { cuerpo: { punchId: id, reason: motivo, note: nota } });
  }

  // Permisos (verlos: quien ve empleados; registrarlos y anularlos: rol ADMIN)
  permisos(empleadoId) { return this.llamar(`api/admin/leaves?employeeId=${empleadoId}`, { metodo: 'GET' }); }
  registrarPermiso(empleadoId, { tipo, desde, hasta, nota }) {
    return this.llamar('api/admin/leaves',
      { cuerpo: { employeeId: empleadoId, type: tipo, from: desde, to: hasta, note: nota?.trim() || null } });
  }
  anularPermiso(id) { return this.llamar(`api/admin/leaves/${id}/cancel`); }

  // Feriados (verlos: todos; cambiarlos: rol ADMIN). Valen hacia atrás.
  feriados(anio) { return this.llamar(`api/admin/company/holidays?year=${anio}`, { metodo: 'GET' }); }
  guardarFeriado({ id = null, fecha, nombre }) {
    const cuerpo = { date: fecha, name: nombre };
    return id
      ? this.llamar(`api/admin/company/holidays/${id}`, { metodo: 'PUT', cuerpo })
      : this.llamar('api/admin/company/holidays', { cuerpo });
  }
  quitarFeriado(id) { return this.llamar(`api/admin/company/holidays/${id}`, { metodo: 'DELETE' }); }
  importarFeriados(anio) { return this.llamar(`api/admin/company/holidays/import?year=${anio}`); }

  // Sedes (verlas: quien ve empleados; cambiarlas: rol ADMIN)
  sedes() { return this.llamar('api/admin/sites', { metodo: 'GET' }); }
  guardarSede({ id, nombre, conUbicacion, latitud, longitud, radio }) {
    const cuerpo = conUbicacion
      ? { name: nombre, latitude: latitud, longitude: longitud, radiusM: radio }
      : { name: nombre, latitude: null, longitude: null, radiusM: null };
    return id
      ? this.llamar(`api/admin/sites/${id}`, { metodo: 'PUT', cuerpo })
      : this.llamar('api/admin/sites', { cuerpo });
  }
  desactivarSede(id) { return this.llamar(`api/admin/sites/${id}/deactivate`); }
  reactivarSede(id) { return this.llamar(`api/admin/sites/${id}/reactivate`); }
}

/** Regla del editor de sedes. Devuelve el problema, o null si está bien. */
export function problemaDeSede({ nombre, conUbicacion, latitud, longitud, radio }) {
  if (!nombre?.trim()) {
    return 'Escribe el nombre de la sede.';
  }
  if (!conUbicacion) {
    return null;
  }
  if (latitud === null || longitud === null) {
    return 'Toca el mapa para marcar dónde está la sede.';
  }
  if (!(radio >= 50 && radio <= 50_000)) {
    return 'El radio debe estar entre 50 m y 50 km.';
  }
  return null;
}

/** Regla del teletrabajo (fechas AAAA-MM-DD; se comparan como texto). Devuelve el problema, o null. */
export function problemaDeTeletrabajo({ desde, hasta }, hoy) {
  if (!desde || !hasta) {
    return 'Elige las fechas «desde» y «hasta».';
  }
  if (desde > hasta) {
    return '«Desde» no puede ser posterior a «hasta».';
  }
  if (hasta < hoy) {
    return 'Ese período ya terminó.';
  }
  return null;
}

/** Límites del aviso de privacidad: los mismos que el servidor. */
export const AVISO = { TEXTO_MAXIMO: 8000, CONTACTO_MAXIMO: 200, DIAS_MINIMOS: 30, DIAS_MAXIMOS: 365 };

/** borrador: { texto, contacto, dias, version } → el cuerpo que espera el servidor. */
export function cuerpoAviso({ texto, contacto, dias, version }) {
  return { text: texto, contact: contacto, retentionDays: dias, currentVersion: version };
}

/** Mismos límites que el servidor. Devuelve el problema, o null. */
export function problemaDeAviso({ texto, contacto, dias }) {
  const t = (texto ?? '').trim();
  if (!t) return 'Escribe el texto del aviso.';
  if (t.length > AVISO.TEXTO_MAXIMO) return `El texto puede tener hasta ${AVISO.TEXTO_MAXIMO} caracteres.`;
  if ((contacto ?? '').trim().length > AVISO.CONTACTO_MAXIMO) {
    return `El contacto puede tener hasta ${AVISO.CONTACTO_MAXIMO} caracteres.`;
  }
  if (!Number.isInteger(dias) || dias < AVISO.DIAS_MINIMOS || dias > AVISO.DIAS_MAXIMOS) {
    return `Los días van de ${AVISO.DIAS_MINIMOS} a ${AVISO.DIAS_MAXIMOS}.`;
  }
  return null;
}

/** «base-1» → «la plantilla base (v1)»; «empresa-3» → «la versión 3». */
export function nombreVersionAviso(clave) {
  const [origen, numero] = String(clave ?? '').split('-');
  if (origen === 'base') return `la plantilla base (v${numero})`;
  if (origen === 'empresa') return `la versión ${numero}`;
  return String(clave ?? '—');
}

/**
 * Lo que dice la ficha del empleado. fecha: cómo escribir un instante (la vista decide el formato).
 * Si no aceptó la vigente, se dice claro: no puede marcar hasta hacerlo.
 */
export function textoAcuseAviso({ acceptedVersion, acceptedAt, upToDate }, fecha) {
  if (upToDate) return `Aceptó ${nombreVersionAviso(acceptedVersion)} el ${fecha(acceptedAt)}.`;
  const pendiente = 'No puede marcar hasta que lo lea en la app y toque «Entendido».';
  if (!acceptedVersion) return `Todavía no acepta el aviso. ${pendiente}`;
  return `Aceptó ${nombreVersionAviso(acceptedVersion)} el ${fecha(acceptedAt)}, pero ya hay una nueva. ${pendiente}`;
}

/** Mismos rangos que el servidor. Devuelve el problema, o null. */
export function problemaDeReglas({ intervalo, jornada }) {
  if (!Number.isInteger(intervalo) || intervalo < 10 || intervalo > 1800) {
    return 'El tiempo mínimo entre marcaciones va de 10 a 1800 segundos.';
  }
  if (!Number.isInteger(jornada) || jornada < 2 || jornada > 24) {
    return 'La jornada máxima va de 2 a 24 horas.';
  }
  return null;
}

/** Los días en el orden del panel, con su nombre. */
export const DIAS = [['MONDAY', 'Lunes'], ['TUESDAY', 'Martes'], ['WEDNESDAY', 'Miércoles'], ['THURSDAY', 'Jueves'],
  ['FRIDAY', 'Viernes'], ['SATURDAY', 'Sábado'], ['SUNDAY', 'Domingo']];

/**
 * Mismas reglas que el servidor: desde hoy o después (AAAA-MM-DD, se comparan como texto), tolerancia de 0 a 120
 * y al menos un día con entrada y salida distintas. Devuelve el problema, o null.
 */
export function problemaDeHorario({ desde, tolerancia, dias }, hoy) {
  if (!desde || desde < hoy) {
    return 'El horario rige desde hoy o una fecha futura: el pasado no se cambia.';
  }
  if (!Number.isInteger(tolerancia) || tolerancia < 0 || tolerancia > 120) {
    return 'La tolerancia va de 0 a 120 minutos.';
  }
  if (!dias.length) {
    return 'Marca al menos un día que se trabaje.';
  }
  const incompleto = dias.find(({ entrada, salida }) => !entrada || !salida || entrada === salida);
  if (incompleto) {
    const nombre = DIAS.find(([dia]) => dia === incompleto.dia)[1];
    return `${nombre}: pon la entrada y la salida (distintas).`;
  }
  return null;
}

/** El mismo rango que el servidor para la fecha de ingreso. */
export const DIAS_ATRAS_INGRESO = 366;
export const DIAS_ADELANTE_INGRESO = 60;

const conFecha = (fecha) => (fecha ? `?date=${encodeURIComponent(fecha)}` : '');

/**
 * Lo que el panel puede revisar antes de corregir un período (el resto, como los cruces o las marcas que
 * quedarían fuera, lo decide el servidor). abierto: sigue trabajando, así que no lleva fin.
 */
export function problemaDeCorreccionPeriodo({ desde, hasta, abierto }, hoy) {
  if (!desde) return 'Elige la fecha de inicio.';
  if (desde < sumarDiasIso(hoy, -DIAS_ATRAS_INGRESO) || desde > sumarDiasIso(hoy, DIAS_ADELANTE_INGRESO)) {
    return `El inicio puede ser de hasta ${DIAS_ATRAS_INGRESO} días atrás o ${DIAS_ADELANTE_INGRESO} adelante.`;
  }
  if (abierto) return null;
  if (!hasta) return 'Elige la fecha de fin.';
  if (hasta < desde) return 'El fin debe ser igual o posterior al inicio.';
  if (hasta > hoy) return 'El fin no puede ser una fecha futura.';
  return null;
}

/** Un período laboral en palabras: «05/01/2027 – hoy» o «05/01/2027 – 20/03/2027». */
export const periodoLaboral = ({ from, to }) => `${fechaDia(from)} – ${to ? fechaDia(to) : 'hoy'}`;

/** Lo mismo que valida el servidor: un día del mes en curso (hasta hoy), hora, tipo, motivo y nota corta. */
export function problemaDeMarcaManual({ dia, hora, tipo, motivo, nota }, hoy) {
  if (!dia || dia > hoy || dia < `${hoy.slice(0, 8)}01`) return 'Elige un día del mes en curso, hasta hoy.';
  if (!hora) return 'Pon la hora de la marca.';
  if (tipo !== 'ENTRADA' && tipo !== 'SALIDA') return 'Elige si es entrada o salida.';
  if (!MOTIVOS_CORRECCION[motivo]) return 'Elige el motivo.';
  if ((nota ?? '').trim().length > 200) return 'La nota puede tener hasta 200 caracteres.';
  return null;
}

/** Lo mismo que valida el servidor: tipo, fechas en orden (hasta un año) y observación corta. */
export function problemaDePermiso({ tipo, desde, hasta, nota }) {
  if (!TIPOS_PERMISO[tipo]) return 'Elige el tipo de permiso.';
  if (!desde || !hasta) return 'Pon la fecha de inicio y la de fin.';
  if (hasta < desde) return 'La fecha «Hasta» debe ser igual o posterior a «Desde».';
  if (sumarDiasIso(desde, 365) < hasta) return 'Un permiso puede durar hasta un año.';
  if ((nota ?? '').trim().length > 200) return 'La observación puede tener hasta 200 caracteres.';
  return null;
}

function sumarDiasIso(iso, dias) {
  const d = new Date(`${iso}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + dias);
  return d.toISOString().slice(0, 10);
}

/** Lo mismo que valida el servidor: fecha y un nombre de hasta 80 caracteres. */
export function problemaDeFeriado({ fecha, nombre }) {
  if (!fecha) return 'Elige la fecha del feriado.';
  const limpio = (nombre ?? '').trim();
  if (!limpio) return 'Ponle un nombre al feriado.';
  if (limpio.length > 80) return 'El nombre puede tener hasta 80 caracteres.';
  return null;
}

/** «Viernes 01/01/2027» (la fecha de un feriado, sin zona horaria). */
export function diaDeFeriado(iso) {
  const [anio, mes, dia] = iso.split('-').map(Number);
  const nombre = DIAS_SEMANA[new Date(Date.UTC(anio, mes - 1, dia)).getUTCDay()];
  return `${nombre} ${fechaDia(iso)}`;
}

const DIAS_SEMANA = ['Domingo', 'Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado'];

/** Cada página del historial trae como mucho esto (si trae menos, no hay más). */
export const TAMANO_HISTORIAL = 50;

/** Un rango de fechas del historial abarca como mucho esto (igual que el servidor). */
export const MESES_HISTORIAL = 3;

/** Lo que se hizo, en palabras. El orden es el del filtro «Acción». */
export const ACCIONES = {
  EMPLOYEE_CREATED: 'Dio de alta un empleado',
  EMPLOYEE_DEACTIVATED: 'Dio de baja un empleado',
  EMPLOYEE_REACTIVATED: 'Reactivó un empleado',
  EMPLOYMENT_PERIOD_CORRECTED: 'Corrigió el período laboral',
  EMPLOYEE_PIN_RESET: 'Restableció el PIN de un empleado',
  EMPLOYEE_SITE_CHANGED: 'Cambió de sede a un empleado',
  EMPLOYEE_PUNCH_MODE_CHANGED: 'Cambió cómo marca un empleado',
  EMPLOYEE_ATTENDANCE_CONTROL_CHANGED: 'Cambió el control de horario de un empleado',
  MOBILE_DEVICE_RELEASED: 'Liberó el celular de un empleado',
  REMOTE_WORK_ADDED: 'Registró teletrabajo',
  REMOTE_WORK_REMOVED: 'Quitó un período de teletrabajo',
  COMPANY_RULES_UPDATED: 'Cambió las reglas de marcación',
  PRIVACY_NOTICE_PUBLISHED: 'Publicó el aviso de privacidad',
  SCHEDULE_SAVED: 'Programó el horario',
  SCHEDULE_CANCELLED: 'Canceló un horario programado',
  SITE_CREATED: 'Agregó una sede',
  SITE_UPDATED: 'Cambió una sede',
  SITE_DEACTIVATED: 'Desactivó una sede',
  SITE_REACTIVATED: 'Reactivó una sede',
  DESK_MODE_CONFIGURED: 'Configuró el modo escritorio',
  DESK_MODE_DISABLED: 'Volvió al modo tablet',
  ADMINISTRATOR_CREATED: 'Dio acceso al panel a una persona',
  ADMINISTRATOR_ROLE_CHANGED: 'Cambió el rol de una administradora',
  ADMINISTRATOR_DEACTIVATED: 'Quitó el acceso al panel a una persona',
  ADMINISTRATOR_ACCESS_LINK_ISSUED: 'Emitió un enlace de acceso al panel',
  TABLET_REGISTERED: 'Registró una tablet',
  TABLET_DEACTIVATED: 'Desactivó una tablet',
  PUNCH_ADDED_MANUAL: 'Agregó una marca manual',
  PUNCH_ANNULLED: 'Anuló una marca',
  ADMINISTRATOR_EMPLOYEE_LINKED: 'Indicó qué empleado es una persona del panel',
  LEAVE_CREATED: 'Registró un permiso',
  LEAVE_CANCELLED: 'Anuló un permiso',
  HOLIDAY_ADDED: 'Agregó un feriado',
  HOLIDAY_UPDATED: 'Cambió un feriado',
  HOLIDAY_REMOVED: 'Quitó un feriado',
  HOLIDAYS_IMPORTED: 'Cargó los feriados nacionales',
  COMPANY_CREATED: 'Creó la empresa',
};

/** Acciones cuyos datos son valores (un alta, un período), no un «antes → después». */
const SIN_FLECHA = new Set(['EMPLOYEE_CREATED', 'REMOTE_WORK_ADDED', 'REMOTE_WORK_REMOVED', 'SITE_CREATED',
  'ADMINISTRATOR_CREATED', 'ADMINISTRATOR_ACCESS_LINK_ISSUED', 'TABLET_REGISTERED', 'COMPANY_CREATED', 'HOLIDAY_ADDED',
  'HOLIDAY_REMOVED', 'HOLIDAYS_IMPORTED', 'LEAVE_CREATED', 'LEAVE_CANCELLED', 'PUNCH_ADDED_MANUAL', 'PUNCH_ANNULLED']);

/** Un mismo campo puede leerse distinto según la acción (en teletrabajo, «from» es «Desde», no «Rige desde»). */
const ETIQUETAS_POR_ACCION = {
  REMOTE_WORK_ADDED: { from: 'Desde' },
  REMOTE_WORK_REMOVED: { from: 'Desde' },
  LEAVE_CREATED: { from: 'Desde' },
  LEAVE_CANCELLED: { from: 'Desde' },
  EMPLOYEE_REACTIVATED: { startDate: 'Vuelve desde' },
  EMPLOYMENT_PERIOD_CORRECTED: { startDate: 'Inicio', endDate: 'Fin' },
};

/** Campos que, sin valor anterior, se leen como un dato y no como un cambio (de quién se trata, una fecha). */
const CONTEXTO = new Set(['employee', 'administrator', 'tablet', 'site', 'startDate', 'endDate']);

const MODOS = { TABLET: 'con tablet', DESK: 'desde su computadora' };
const PROPOSITOS = { ACTIVATE: 'activar la cuenta', RESET: 'restablecer la contraseña' };

/** La consulta del historial: solo los filtros que vienen. */
export function consultaHistorial(pagina, { accion, empleadoId, desde, hasta } = {}) {
  const q = new URLSearchParams({ page: String(pagina) });
  if (accion) q.set('action', accion);
  if (empleadoId) q.set('employeeId', String(empleadoId));
  if (desde) q.set('from', desde);
  if (hasta) q.set('to', hasta);
  return q.toString();
}

/** El mismo límite que el servidor: con las dos fechas, en orden y hasta 3 meses. */
export function problemaDeFiltroHistorial({ desde, hasta } = {}) {
  if (!desde || !hasta) return null;
  if (hasta < desde) return 'La fecha «Hasta» debe ser igual o posterior a «Desde».';
  const limite = new Date(`${desde}T00:00:00Z`);
  limite.setUTCMonth(limite.getUTCMonth() + MESES_HISTORIAL);
  if (hasta > limite.toISOString().slice(0, 10)) return `Elige un rango de hasta ${MESES_HISTORIAL} meses.`;
  return null;
}

/** 30 → «30 s»; 60 → «1 min»; 90 → «90 s». */
export const duracion = (segundos) => (segundos % 60 === 0 ? `${segundos / 60} min` : `${segundos} s`);

const conGuion = (formato) => (v) => (v == null ? '—' : formato(v));

/** «2027-01-05» → «05/01/2027» (es una fecha, no un instante: sin zona horaria). */
const fechaDia = (iso) => iso.split('-').reverse().join('/');

const siNo = (v) => (v ? 'sí' : 'no');

const CAMPOS = {
  employee: ['Empleado', conGuion(String)],
  administrator: ['Persona', conGuion(String)],
  tablet: ['Tablet', conGuion(String)],
  site: ['Sede', conGuion(String)],
  leaveType: ['Tipo', conGuion((v) => TIPOS_PERMISO[v] ?? v)],
  punchType: ['Marca', conGuion((v) => (v === 'ENTRADA' ? 'Entrada' : 'Salida'))],
  at: ['Hora', conGuion((v) => `${fechaDia(v.slice(0, 10))} ${v.slice(11, 16)}`)],
  reason: ['Motivo', conGuion((v) => MOTIVOS_CORRECCION[v] ?? v)],
  selfCorrection: ['Autocorrección', siNo],
  sameAsEmployee: ['Es el empleado', conGuion(String)],
  code: ['Código', conGuion(String)],
  name: ['Nombre', conGuion(String)],
  position: ['Cargo', conGuion(String)],
  email: ['Correo', conGuion(String)],
  role: ['Rol', conGuion((v) => ROLES[v] ?? v)],
  purpose: ['Para', conGuion((v) => PROPOSITOS[v] ?? v)],
  active: ['Activo', siNo],
  punchMode: ['Cómo marca', conGuion((v) => MODOS[v] ?? v)],
  latitude: ['Latitud', conGuion(String)],
  longitude: ['Longitud', conGuion(String)],
  radiusM: ['Radio', conGuion((v) => `${v} m`)],
  primaryColor: ['Color', conGuion(String)],
  minIntervalSeconds: ['Espera mínima entre marcaciones', (v) => duracion(v)],
  maxWorkdayHours: ['Jornada máxima', (v) => `${v} h`],
  outOfZone: ['Fuera de zona', (v) => (v === 'RECHAZAR' ? 'no se registra' : 'se registra')],
  validateNetwork: ['La tablet verifica la red', (v) => (v ? 'sí' : 'no')],
  version: ['Aviso', conGuion(nombreVersionAviso)],
  retentionDays: ['Días que se guardan fotos y ubicación', conGuion((v) => `${v} días`)],
  contact: ['Contacto de privacidad', conGuion(String)],
  from: ['Rige desde', conGuion(fechaDia)],
  to: ['Hasta', conGuion(fechaDia)],
  date: ['Fecha', conGuion(fechaDia)],
  year: ['Año', conGuion(String)],
  added: ['Agregados', conGuion(String)],
  startDate: ['Fecha de ingreso', conGuion(fechaDia)],
  endDate: ['Último día', conGuion(fechaDia)],
  toleranceMinutes: ['Tolerancia', conGuion((v) => `${v} min`)],
  ...Object.fromEntries(DIAS.map(([dia, nombre]) => [dia.toLowerCase(), [nombre, (v) => v ?? 'no se trabaja']])),
  attendanceControl: ['Control de horario', siNo],
};

/**
 * Una línea del historial en palabras: { accion, detalles: ['Jornada máxima: 16 h → 12 h', …] }.
 * Un campo o una acción que el panel aún no conoce se muestra tal cual (el servidor puede ser más nuevo).
 */
export function describirCambio({ action, changes = {} }) {
  const detalles = Object.entries(changes)
    .sort(([a], [b]) => orden(a) - orden(b))
    .map(([campo, { before, after }]) => {
      const [general, formato] = CAMPOS[campo] ?? [campo, (v) => String(v ?? '—')];
      const etiqueta = ETIQUETAS_POR_ACCION[action]?.[campo] ?? general;
      if (CONTEXTO.has(campo) && before == null) return `${etiqueta}: ${formato(after)}`;   // de quién, no un cambio
      if (SIN_FLECHA.has(action)) return `${etiqueta}: ${formato(after ?? before)}`;      // un alta o un período
      return `${etiqueta}: ${formato(before)} → ${formato(after)}`;
    });
  return { accion: ACCIONES[action] ?? action, detalles };
}

function orden(campo) {
  const i = Object.keys(CAMPOS).indexOf(campo);
  return i === -1 ? Number.MAX_SAFE_INTEGER : i;
}

/** Empleados cuyo nombre, código o cargo contiene lo que se busca. */
export function filtrarEmpleados(empleados, busqueda) {
  return empleados.filter((e) => coincide(busqueda, e.name, e.code, e.position));
}

/** Lo que muestra el panel de cada rol. */
export const ROLES = {
  ADMIN: 'Administración',
  SUPPORT: 'Soporte',
  READER: 'Lectura',
};

/** Las fotos se piden una por una, como imágenes. */
export const urlFoto = (marcacionId) => `api/admin/punches/${marcacionId}/photo`;
