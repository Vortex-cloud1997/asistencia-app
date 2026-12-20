import { nombreOrigen } from '../shared/etiquetas.js';
import { fechaCorta, hora, sumarDias } from '../shared/tiempo.js';

/**
 * Debajo del título: el horario del día, o por qué no hay atrasos. atrasos: lo que respondió
 * /api/admin/lateness (null si no se pudo pedir).
 */
export function subtitulo(atrasos) {
  if (!atrasos) {
    return '';
  }
  if (!atrasos.configured) {
    return 'Configura el horario de tu empresa para ver atrasos';
  }
  if (atrasos.holiday) {
    return `Feriado: ${atrasos.holiday}. Nadie queda ausente; las marcas se ven, sin atrasos`;
  }
  if (!atrasos.workingDay) {
    return 'Día no laborable según el horario: las marcas se ven, sin atrasos';
  }
  return `Entrada a las ${atrasos.start.slice(0, 5)}, con ${atrasos.toleranceMinutes} min de gracia`;
}

/**
 * Cómo está cada persona según los atrasos que calculó el backend (el panel no calcula atrasos):
 * SOLO_SALIDA · SIN_CONTROL (cargo de confianza) · SIN_HORARIO · NO_LABORABLE · FERIADO · JUSTIFICADO ·
 * A_TIEMPO · ATRASO.
 */
function estado(fila, atrasos, delEmpleado, permiso) {
  if (!fila.entrada) return 'SOLO_SALIDA';
  if (delEmpleado?.exempt) return 'SIN_CONTROL';
  if (!atrasos?.configured) return 'SIN_HORARIO';
  if (!atrasos.workingDay) return 'NO_LABORABLE';
  if (atrasos.holiday) return 'FERIADO';
  if (permiso) return 'JUSTIFICADO';
  return delEmpleado?.minutesLate > 0 ? 'ATRASO' : 'A_TIEMPO';
}

/**
 * Una fila por empleado (por id: los nombres pueden repetirse), con primera entrada y última salida.
 * Los registros ya vienen ordenados por hora. atrasos: la respuesta de /api/admin/lateness (o null).
 */
export function resumir(registros, atrasos = null) {
  const porPersona = new Map();
  for (const r of registros) {
    const fila = porPersona.get(r.empleadoId)
      ?? { empleadoId: r.empleadoId, nombre: r.nombre, iniciales: r.iniciales, entrada: null, salida: null,
        fotoEntrada: null, fotoSalida: null, lugarEntrada: null, lugarSalida: null, marcas: 0 };
    fila.marcas += 1;   // todas (almuerzo incluido): si son más de 2, el detalle está en «Marcaciones»
    if (r.tipo === 'ENTRADA' && !fila.entrada) {
      fila.entrada = r.fechaHora;
      fila.fotoEntrada = r.conFoto ? r.marcacionId : null;
      fila.lugarEntrada = lugar(r);
    }
    if (r.tipo === 'SALIDA') {
      fila.salida = r.fechaHora;
      fila.fotoSalida = r.conFoto ? r.marcacionId : null;
      fila.lugarSalida = lugar(r);
    }
    porPersona.set(r.empleadoId, fila);
  }
  const porEmpleado = new Map((atrasos?.employees ?? []).map((a) => [a.employeeId, a]));
  const permisoDe = new Map((atrasos?.justified ?? []).map((j) => [j.employeeId, j.leaveType]));
  const conMarcas = [...porPersona.values()].map((fila) => {
    const delEmpleado = porEmpleado.get(fila.empleadoId);
    const permiso = permisoDe.get(fila.empleadoId) ?? null;
    return { ...fila, atraso: delEmpleado?.minutesLate ?? null, permiso,
      estado: estado(fila, atrasos, delEmpleado, permiso) };
  });
  // Sin marcas (lo decide el backend): quien no ha marcado (o ya es ausencia) y quien tiene permiso ese día
  const sinFila = (m, estadoSinMarcas, permiso = null) => ({ empleadoId: m.employeeId, nombre: m.name,
    iniciales: iniciales(m.name), entrada: null, salida: null, fotoEntrada: null, fotoSalida: null, lugarEntrada: null,
    lugarSalida: null, marcas: 0, atraso: null, permiso, estado: estadoSinMarcas });
  const sinMarcar = (atrasos?.missing ?? [])
    .filter((m) => !porPersona.has(m.employeeId))
    .map((m) => sinFila(m, m.absent ? 'AUSENTE' : 'SIN_MARCAR'));
  const justificados = (atrasos?.justified ?? [])
    .filter((j) => !porPersona.has(j.employeeId))
    .map((j) => sinFila(j, 'JUSTIFICADO', j.leaveType));
  return [...conMarcas, ...sinMarcar, ...justificados];
}

/** Ausente o «no ha marcado»: los dos cuentan en el indicador «Sin marcar». */
const sinMarca = (f) => f.estado === 'SIN_MARCAR' || f.estado === 'AUSENTE';

/** «Ana Pérez» → «AP». */
export function iniciales(nombre) {
  return String(nombre ?? '').trim().split(/\s+/).slice(0, 2).map((p) => p.charAt(0).toUpperCase()).join('');
}

/**
 * Desde dónde se marcó, listo para mostrar.
 * { origen: 'Tablet' | 'Celular', distancia: '55 m' | null, precision: '±18 m' | null,
 *   fueraDeZona: boolean, mapa: url de OpenStreetMap | null, sede: nombre | null, otraSede: boolean,
 *   teletrabajo: boolean, borrada: boolean }
 * borrada: su foto (y en las del celular, su ubicación) se borró por el plazo del aviso de privacidad. Que no tenga
 * coordenadas entonces no quiere decir «sin ubicación»: «fuera de zona» es solo lo que se decidió al marcar.
 * Origen: TABLET «Tablet» · DESK «Celular» (escaneó el QR de su PC) · REMOTE «App, sin QR» (teletrabajo con tablet) ·
 * MANUAL «Manual» (la agregó la ADMIN al corregir).
 */
export function lugar({ origen, ubicacion, sede = null, otraSede = false, teletrabajo = false, datosBorrados = false }) {
  const borrada = Boolean(datosBorrados);
  if (origen === 'MANUAL') {
    return { origen: nombreOrigen(origen), distancia: null, precision: null, fueraDeZona: false, mapa: null,
      sede: null, otraSede: false, teletrabajo: false, borrada: false };
  }
  if (origen !== 'DESK' && origen !== 'REMOTE') {
    return { origen: nombreOrigen(origen), distancia: null, precision: null, fueraDeZona: false, mapa: null, sede,
      otraSede, teletrabajo: false, borrada };
  }
  const u = ubicacion ?? {};
  if (borrada) {
    return { origen: nombreOrigen(origen), distancia: null, precision: null, fueraDeZona: Boolean(u.fueraDeZona),
      mapa: null, sede, otraSede, teletrabajo, borrada };
  }
  const conCoordenadas = u.latitud != null && u.longitud != null;
  return {
    origen: nombreOrigen(origen),
    distancia: u.distanciaM != null ? metros(u.distanciaM) : null,
    precision: u.precisionM != null ? `±${metros(u.precisionM)}` : null,
    fueraDeZona: Boolean(u.fueraDeZona) || !conCoordenadas,
    mapa: conCoordenadas ? urlMapa(u.latitud, u.longitud) : null,
    sede,
    otraSede,
    teletrabajo,
    borrada: false,
  };
}

/** 55 → «55 m»; 1234 → «1,2 km». */
export function metros(valor) {
  return valor >= 1000 ? `${(valor / 1000).toFixed(1).replace('.', ',')} km` : `${valor} m`;
}

/** OpenStreetMap con un marcador en el punto: sin llave ni cuenta. */
export function urlMapa(latitud, longitud) {
  return `https://www.openstreetmap.org/?mlat=${latitud}&mlon=${longitud}#map=18/${latitud}/${longitud}`;
}

/** Atrasos primero (el mayor arriba); después por nombre. */
export function ordenarPorAtraso(filas) {
  return [...filas].sort((a, b) => (b.atraso ?? -1) - (a.atraso ?? -1) || a.nombre.localeCompare(b.nombre));
}

/** Sin tildes y en minúsculas: «Pérez» se encuentra escribiendo «perez». */
export const normalizar = (texto) => String(texto ?? '').normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().trim();

/** ¿Alguno de los campos contiene lo que se busca? Sin búsqueda, todo coincide. */
export function coincide(busqueda, ...campos) {
  const buscado = normalizar(busqueda);
  return !buscado || campos.some((campo) => normalizar(campo).includes(buscado));
}

/** Qué personas entran en cada indicador (los mismos criterios con que se cuentan). */
const EN_INDICADOR = {
  ATRASO: (f) => f.entrada && f.estado === 'ATRASO',
  A_TIEMPO: (f) => f.entrada && f.estado === 'A_TIEMPO',
  PRESENTES: (f) => Boolean(f.entrada),
  SALIERON: (f) => Boolean(f.salida),
  SIN_MARCAR: sinMarca,
  FUERA: (f) => Boolean(f.lugarEntrada?.fueraDeZona || f.lugarSalida?.fueraDeZona),
};

/** filtro: { texto, estado } donde estado es una clave de EN_INDICADOR o null (todos). */
export function filtrarFilas(filas, { texto = '', estado = null } = {}) {
  const enIndicador = EN_INDICADOR[estado] ?? (() => true);
  return filas.filter((f) => enIndicador(f) && coincide(texto, f.nombre));
}

export function indicadores(filas) {
  const presentes = filas.filter((f) => f.entrada);
  return {
    presentes: presentes.length,
    aTiempo: presentes.filter((f) => f.estado === 'A_TIEMPO').length,
    atrasos: presentes.filter((f) => f.estado === 'ATRASO').length,
    salieron: filas.filter((f) => f.salida).length,
    otraSede: filas.filter((f) => f.lugarEntrada?.otraSede || f.lugarSalida?.otraSede).length,
    teletrabajo: filas.filter((f) => f.lugarEntrada?.teletrabajo || f.lugarSalida?.teletrabajo).length,
    fueraDeZona: filas.filter((f) => f.lugarEntrada?.fueraDeZona || f.lugarSalida?.fueraDeZona).length,
    sinMarcar: filas.filter(sinMarca).length,
  };
}

/** La columna «Novedad» del CSV del día (el tipo de permiso va en código: el panel no lo traduce aquí). */
const NOVEDAD_CSV = { AUSENTE: 'Ausente', SIN_MARCAR: 'No ha marcado', JUSTIFICADO: 'Justificado', FERIADO: 'Feriado' };

/**
 * CSV que Excel abre bien: separador ";" (el BOM para las tildes lo agrega la descarga).
 * Sin el enlace al mapa: la ubicación del celular no sale del panel (privacidad); solo la distancia y «fuera de zona».
 */
export function csv(filas) {
  const lineas = [['Empleado', 'Entrada', 'Salida', 'Marcas del día', 'Atraso (min)',
    'Origen entrada', 'Sede entrada', 'Otra sede entrada', 'Teletrabajo entrada', 'Fuera de zona entrada',
    'Distancia entrada',
    'Origen salida', 'Sede salida', 'Otra sede salida', 'Teletrabajo salida', 'Fuera de zona salida',
    'Distancia salida', 'Novedad']];
  const columnas = (l) => (l
    ? [l.origen, l.sede ?? '', l.otraSede ? 'Sí' : 'No', l.teletrabajo ? 'Sí' : 'No', l.fueraDeZona ? 'Sí' : 'No',
      l.distancia ?? '']
    : ['', '', '', '', '', '']);
  for (const f of filas) {
    lineas.push([f.nombre, f.entrada ? hora(f.entrada) : '', f.salida ? hora(f.salida) : '', f.marcas ?? 0,
      f.atraso ?? '', ...columnas(f.lugarEntrada), ...columnas(f.lugarSalida), NOVEDAD_CSV[f.estado] ?? '']);
  }
  return aCsv(lineas);
}

/** Filas a CSV que Excel abre bien: todo entre comillas, separador «;». */
function aCsv(lineas) {
  return lineas.map((l) => l.map((v) => `"${String(v).replaceAll('"', '""')}"`).join(';')).join('\r\n');
}

// ---------- Resumen por período (para la nómina) ----------
/** Como mucho estos días por consulta: lo mismo que acepta el backend. */
export const DIAS_MAXIMOS_PERIODO = 62;

/** Períodos de un toque. hoy: «AAAA-MM-DD». */
export function periodoPredefinido(nombre, hoy) {
  const [anio, mes] = hoy.split('-').map(Number);
  const primeroDe = (a, m) => `${a}-${String(m).padStart(2, '0')}-01`;
  switch (nombre) {
    case 'ESTE_MES': return { desde: primeroDe(anio, mes), hasta: hoy };
    case 'MES_PASADO': {
      const [a, m] = mes === 1 ? [anio - 1, 12] : [anio, mes - 1];
      return { desde: primeroDe(a, m), hasta: sumarDias(primeroDe(anio, mes), -1) };
    }
    case 'ULTIMOS_7': return { desde: sumarDias(hoy, -6), hasta: hoy };
    default: return null;
  }
}

/** El problema del período elegido, o null si está bien. maximo: días que acepta el backend. */
export function problemaDePeriodo({ desde, hasta }, maximo = DIAS_MAXIMOS_PERIODO) {
  if (!desde || !hasta) return 'Elige la fecha inicial y la final.';
  if (hasta < desde) return 'La fecha final debe ser igual o posterior a la inicial.';
  const dias = Math.round((Date.parse(`${hasta}T00:00:00Z`) - Date.parse(`${desde}T00:00:00Z`)) / 86_400_000) + 1;
  if (dias > maximo) return `Elige como mucho ${maximo} días.`;
  return null;
}

/** 545 → «9:05» (horas y minutos, como en un reloj; las horas pueden pasar de 24). */
export function horasYMinutos(minutos) {
  return `${Math.floor(minutos / 60)}:${String(minutos % 60).padStart(2, '0')}`;
}

/** 545 → «9,08» horas: así lo suma Excel. */
const horasDecimales = (minutos) => (minutos / 60).toFixed(2).replace('.', ',');

/** El resumen para la nómina; sedes: [{ id, name }] para poner el nombre de la sede. */
export function csvPeriodo(filas, sedes = []) {
  const nombreSede = new Map(sedes.map((s) => [s.id, s.name]));
  const lineas = [['Código', 'Empleado', 'Sede', 'Estado', 'Control de horario', 'Días laborables', 'Asistió',
    'Justificados', 'Ausencias', 'Pendiente', 'Atrasos (veces)', 'Atraso (min)', 'Jornadas sin salida',
    'Días de descanso trabajados', 'Horas trabajadas']];
  const fecha = (iso) => iso.split('-').reverse().join('/');
  for (const f of filas) {
    lineas.push([f.code, f.name, nombreSede.get(f.siteId) ?? '',
      f.active ? 'Activo' : `De baja${f.leftOn ? ` desde el ${fecha(f.leftOn)}` : ''}`,
      f.controlled ? 'Sí' : 'No (confianza)', f.workingDays ?? '', f.attendedDays ?? '', f.justifiedDays ?? '',
      f.absentDays ?? '', f.pendingDays ?? '', f.lateCount, f.lateMinutes, f.incompleteWorkdays, f.restDaysWorked,
      horasDecimales(f.workedMinutes)]);
  }
  return aCsv(lineas);
}

// ---------- Marcaciones crudas ----------
/** Como mucho estos días por consulta (unos 3 meses): lo mismo que acepta el backend. */
export const DIAS_MAXIMOS_MARCAS = 92;
/** La tabla muestra las primeras; el CSV trae todas. */
export const MARCAS_EN_PANTALLA = 500;

/** Una marca del backend, lista para la tabla y el CSV. motivos: { OLVIDO: 'Olvidó marcar', … }. */
export function filaDeMarca(m, motivos = {}) {
  return {
    id: m.id,
    fecha: fechaCorta(m.at),
    hora: hora(m.at),
    codigo: m.employeeCode,
    empleado: m.employeeName,
    tipo: m.type === 'ENTRADA' ? 'Entrada' : 'Salida',
    origen: nombreOrigen(m.origin),
    sede: m.site ?? '',
    otraSede: m.otherSite,
    teletrabajo: m.remoteWork,
    fueraDeZona: m.outOfZone,
    foto: m.withPhoto,
    borrada: Boolean(m.dataPurged),
    anulada: m.annulled,
    motivo: m.reason ? (motivos[m.reason] ?? m.reason) : '',
    autocorreccion: m.selfCorrection,
  };
}

/** Una marca por fila, tal cual: sin coordenadas ni notas. */
export function csvMarcas(marcas, motivos = {}) {
  const si = (valor) => (valor ? 'Sí' : 'No');
  const lineas = [['Fecha', 'Hora', 'Código', 'Empleado', 'Tipo', 'Origen', 'Sede', 'Otra sede', 'Teletrabajo',
    'Fuera de zona', 'Foto', 'Motivo (manual)', 'Autocorrección']];
  for (const f of marcas.map((m) => filaDeMarca(m, motivos))) {
    lineas.push([f.fecha, f.hora, f.codigo, f.empleado, f.tipo, f.origen, f.sede, si(f.otraSede), si(f.teletrabajo),
      si(f.fueraDeZona), f.borrada ? 'Borrada por plazo' : si(f.foto), f.motivo, f.autocorreccion ? 'Sí' : '']);
  }
  return aCsv(lineas);
}

// ---------- Orden de las novedades (solo en pantalla: el CSV sale en el orden del servidor) ----------
/** Columnas que se pueden ordenar. Los números empiezan de mayor a menor («más ausencias primero»). */
export const COLUMNAS_NOVEDADES = ['name', 'workingDays', 'attendedDays', 'justifiedDays', 'absentDays', 'pendingDays',
  'lateCount', 'lateMinutes', 'incompleteWorkdays', 'restDaysWorked', 'workedMinutes'];

/** El orden al tocar un encabezado: la misma columna invierte; otra empieza por su sentido natural. */
export function siguienteOrden(actual, columna) {
  if (actual?.columna === columna) return { columna, ascendente: !actual.ascendente };
  return { columna, ascendente: columna === 'name' };
}

/**
 * Ordena una copia. Los vacíos (cargos de confianza: «—») van siempre al final; a igual valor, por nombre.
 * Los minutos de atraso de quien no tiene control de horario cuentan como vacíos, igual que en pantalla.
 */
export function ordenarNovedades(filas, { columna = 'name', ascendente = true } = {}) {
  const valor = (f) => (columna === 'lateMinutes' && !f.controlled ? null : f[columna]);
  const porNombre = (a, b) => a.name.localeCompare(b.name, 'es');
  return [...filas].sort((a, b) => {
    if (columna === 'name') return ascendente ? porNombre(a, b) : porNombre(b, a);
    const [va, vb] = [valor(a), valor(b)];
    if (va == null || vb == null) return (va == null) - (vb == null) || porNombre(a, b);
    return (ascendente ? va - vb : vb - va) || porNombre(a, b);
  });
}
