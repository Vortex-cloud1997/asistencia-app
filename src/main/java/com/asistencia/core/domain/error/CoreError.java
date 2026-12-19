package com.asistencia.core.domain.error;

import com.asistencia.core.domain.model.Administrator;
import com.asistencia.shared.domain.error.ErrorCategory;
import com.asistencia.shared.domain.error.ErrorCode;

import static com.asistencia.shared.domain.error.ErrorCategory.CONFLICT;
import static com.asistencia.shared.domain.error.ErrorCategory.FORBIDDEN;
import static com.asistencia.shared.domain.error.ErrorCategory.INVALID_INPUT;
import static com.asistencia.shared.domain.error.ErrorCategory.NOT_FOUND;
import static com.asistencia.shared.domain.error.ErrorCategory.TOO_MANY_REQUESTS;
import static com.asistencia.shared.domain.error.ErrorCategory.UNAUTHENTICATED;
import static com.asistencia.shared.domain.error.ErrorCategory.UNPROCESSABLE;

/** Rechazos del núcleo de asistencia: los usan todos los modos. */
public enum CoreError implements ErrorCode {

    // Ingreso y sesiones
    CREDENCIALES_INVALIDAS(UNAUTHENTICATED, "Código o PIN incorrectos."),
    DEMASIADOS_INTENTOS(TOO_MANY_REQUESTS, "Demasiados intentos. Espera unos minutos."),
    SESION_INVALIDA(UNAUTHENTICATED, "Vuelve a iniciar sesión."),
    SESION_VENCIDA(UNAUTHENTICATED, "Tu sesión venció por inactividad. Vuelve a ingresar."),
    SESION_REEMPLAZADA(UNAUTHENTICATED, "Ingresaste desde otro dispositivo. Vuelve a ingresar para usar este."),
    SESION_REVOCADA(UNAUTHENTICATED, "Tu sesión fue cerrada. Vuelve a ingresar."),

    // Código QR y marcaciones
    TOKEN_DE_SESION_CERRADA(UNPROCESSABLE, "Este código es de una sesión cerrada. Abre la app de nuevo."),
    TOKEN_NO_EXISTE(UNPROCESSABLE, "Código QR no válido."),
    TOKEN_VENCIDO(UNPROCESSABLE, "El código venció. Muestra el nuevo."),
    TOKEN_YA_USADO(UNPROCESSABLE, "Este código ya se usó."),
    MARCACION_MUY_SEGUIDA(CONFLICT,
            "Ya registraste tu marcación hace un momento. Espera un minuto para volver a marcar."),
    FOTO_NO_ENCONTRADA(NOT_FOUND, "Foto no encontrada."),

    // Empleados y PIN
    EMPLEADO_INACTIVO(FORBIDDEN, "Tu usuario está desactivado. Consulta con Recursos Humanos."),
    EMPLEADO_NO_ENCONTRADO(NOT_FOUND, "Empleado no encontrado."),
    EMPLEADO_YA_DE_BAJA(CONFLICT, "Ese empleado ya está de baja."),
    EMPLEADO_YA_ACTIVO(CONFLICT, "Ese empleado ya está activo."),
    FECHA_DE_INGRESO_NO_VALIDA(INVALID_INPUT, "La fecha de ingreso puede ser de hasta un año atrás o hasta 60 días "
            + "adelante, y un reingreso no puede ser anterior a su ingreso anterior."),
    FECHA_DE_BAJA_NO_VALIDA(INVALID_INPUT, "La fecha de baja no puede ser futura ni anterior a su ingreso."),
    PERIODO_LABORAL_NO_ENCONTRADO(NOT_FOUND, "Período laboral no encontrado."),
    PERIODO_LABORAL_SE_CRUZA(CONFLICT, "Las fechas se cruzan o quedan pegadas a otro período de la misma persona. Si "
            + "no estuvo un tiempo fuera de la empresa, es un solo período."),
    PERIODO_LABORAL_DEJA_MARCAS(CONFLICT, "Con esas fechas quedarían jornadas marcadas fuera de su tiempo en la "
            + "empresa. Si una marca está mal, anúlala primero."),
    PERIODO_LABORAL_DEJA_PERMISOS(CONFLICT, "Con esas fechas quedaría un permiso fuera de su tiempo en la empresa. "
            + "Si el permiso está mal, anúlalo primero."),
    CODIGO_YA_REGISTRADO(CONFLICT, "Ya existe un empleado con ese código en la empresa."),
    PIN_TEMPORAL(FORBIDDEN, "Define tu PIN antes de mostrar tu código."),
    PIN_NO_VALIDO(INVALID_INPUT,
            "El PIN debe tener 4 dígitos, distinto del temporal y no ser obvio (como 0000 o 1234)."),
    PIN_YA_DEFINIDO(CONFLICT, "Tu PIN ya está definido."),
    MARCA_CON_TABLET(FORBIDDEN, "Marcas con la tablet de la entrada: usa MarcaQR en tu celular."),
    MARCA_DESDE_SU_PC(FORBIDDEN, "Marcas desde tu PC: abre la página de tu escritorio y toca «Marcar» en el celular."),

    // Empresas y operador
    EMPRESA_NO_ENCONTRADA(NOT_FOUND, "Empresa no encontrada."),
    EMPRESA_YA_EXISTE(CONFLICT, "Ya existe una empresa con ese código."),
    OPERADOR_NO_AUTORIZADO(UNAUTHENTICATED, "Llave de operador no válida."),
    DATOS_NO_VALIDOS(INVALID_INPUT, "Revisa los datos enviados."),

    // Sedes
    SEDE_NO_ENCONTRADA(NOT_FOUND, "Sede no encontrada."),
    SEDE_YA_EXISTE(CONFLICT, "Ya existe una sede con ese nombre."),
    SEDE_PRINCIPAL(CONFLICT, "La sede principal no se puede desactivar."),
    SEDE_CON_EMPLEADOS(CONFLICT, "La sede tiene empleados activos: cámbialos de sede antes de desactivarla."),
    SEDE_INACTIVA(CONFLICT, "La sede está desactivada."),
    TELETRABAJO_FECHAS_NO_VALIDAS(INVALID_INPUT,
            "Revisa las fechas: «desde» no puede ser posterior a «hasta», el período no puede haber terminado ya "
                    + "y dura como máximo un año."),
    TELETRABAJO_SE_CRUZA(CONFLICT, "Ya tiene teletrabajo en algunos de esos días."),
    TELETRABAJO_NO_ENCONTRADO(NOT_FOUND, "Período de teletrabajo no encontrado."),
    SIN_TELETRABAJO_HOY(FORBIDDEN, "Hoy no tienes teletrabajo: marca con la tablet de tu sede."),
    SEDE_SIN_UBICACION(CONFLICT,
            "Su sede no tiene ubicación en el mapa: quien marca desde su PC la necesita."),
    SEDE_PRINCIPAL_SIN_UBICACION(CONFLICT,
            "En el modo escritorio la sede principal necesita su ubicación en el mapa."),

    // Reglas de la empresa
    REGLAS_NO_VALIDAS(INVALID_INPUT, "Revisa las reglas: el intervalo mínimo va de 10 s a 30 min y la jornada "
            + "máxima de 2 a 24 horas."),
    REGLAS_CAMBIARON(CONFLICT, "Otra administradora acaba de cambiar las reglas. Recarga para ver las actuales."),

    // Horario de la empresa
    HORARIO_NO_VALIDO(INVALID_INPUT, "Revisa el horario: al menos un día laborable, la entrada distinta de la salida "
            + "y una tolerancia de 0 a 120 minutos."),
    HORARIO_FECHA_PASADA(INVALID_INPUT, "El horario rige desde hoy o una fecha futura: el pasado no se cambia."),
    HORARIO_YA_EMPEZO(CONFLICT, "Ese horario ya empezó a regir: no se puede cancelar. Programa otro desde hoy."),
    HORARIO_NO_ENCONTRADO(NOT_FOUND, "Horario no encontrado."),

    // Resumen de asistencia por período
    PERIODO_NO_VALIDO(INVALID_INPUT, "Elige un período de hasta 62 días, con la fecha final igual o posterior "
            + "a la inicial."),

    // Aviso de privacidad
    AVISO_NO_VALIDO(INVALID_INPUT, "Revisa el aviso: el texto es obligatorio (hasta 8000 caracteres), el contacto "
            + "hasta 200 y los días de conservación de 30 a 365."),
    AVISO_PENDIENTE(FORBIDDEN, "Antes de marcar, lee el aviso de privacidad de tu empresa y toca «Entendido»."),
    AVISO_CAMBIO(CONFLICT, "El aviso de privacidad cambió mientras lo revisabas: vuelve a abrirlo para ver la versión vigente."),

    // Vista del empleado
    MES_NO_DISPONIBLE(INVALID_INPUT, "Puedes ver el mes en curso y los 2 anteriores."),

    // Marcaciones crudas
    MARCACIONES_RANGO_NO_VALIDO(INVALID_INPUT, "Elige un rango de hasta 92 días (unos 3 meses), con la fecha final "
            + "igual o posterior a la inicial."),

    // Corrección de marcaciones
    CORRECCION_NO_VALIDA(INVALID_INPUT, "Revisa la corrección: tipo, día y hora (no a futuro), un motivo y una nota "
            + "de hasta 200 caracteres."),
    CORRECCION_FUERA_DEL_MES(INVALID_INPUT, "Solo se pueden corregir días del mes en curso: lo anterior ya pudo "
            + "pagarse en la nómina."),
    CORRECCION_FUERA_DEL_EMPLEO(INVALID_INPUT, "Ese día no trabajaba en la empresa."),
    AUTOCORRECCION_NO_PERMITIDA(FORBIDDEN, "No puedes corregir tus propias marcaciones: pídeselo a otra persona con "
            + "rol de administración."),
    MARCACION_NO_ENCONTRADA(NOT_FOUND, "Marcación no encontrada."),
    MARCACION_YA_ANULADA(CONFLICT, "Esa marcación ya estaba anulada."),

    // Permisos (justificaciones)
    PERMISO_NO_VALIDO(INVALID_INPUT, "Revisa el permiso: tipo, fechas en orden (hasta un año) y una observación de "
            + "hasta 200 caracteres."),
    PERMISO_FUERA_DEL_EMPLEO(INVALID_INPUT, "Las fechas del permiso deben caer mientras trabaja en la empresa."),
    PERMISO_SE_CRUZA(CONFLICT, "Ya tiene un permiso en esas fechas."),
    PERMISO_NO_ENCONTRADO(NOT_FOUND, "Permiso no encontrado."),
    PERMISO_YA_ANULADO(CONFLICT, "Ese permiso ya estaba anulado."),

    // Feriados
    FERIADO_NO_VALIDO(INVALID_INPUT, "Revisa el feriado: una fecha y un nombre de hasta 80 caracteres."),
    FERIADO_YA_EXISTE(CONFLICT, "Ya hay un feriado en esa fecha."),
    FERIADO_NO_ENCONTRADO(NOT_FOUND, "Feriado no encontrado."),
    PLANTILLA_DE_FERIADOS_NO_ENCONTRADA(NOT_FOUND, "Todavía no hay feriados nacionales cargados para ese año. "
            + "Puedes agregarlos uno por uno."),
    PLANTILLA_DE_FERIADOS_NO_VALIDA(INVALID_INPUT, "Revisa la lista: fechas de ese año, sin repetir, cada una con "
            + "su nombre."),

    // Historial de cambios
    HISTORIAL_FILTRO_NO_VALIDO(INVALID_INPUT, "Elige un rango de hasta 3 meses, con la fecha final igual o posterior "
            + "a la inicial."),

    // Panel de administración
    ACCESO_INVALIDO(UNAUTHENTICATED, "Correo o contraseña incorrectos."),
    ENLACE_NO_VALIDO(INVALID_INPUT, "El enlace no es válido o ya venció. Pide uno nuevo."),
    CONTRASENA_NO_VALIDA(INVALID_INPUT,
            "La contraseña debe tener al menos " + Administrator.CONTRASENA_MINIMA + " caracteres."),
    CORREO_YA_REGISTRADO(CONFLICT, "Ya existe una administradora con ese correo."),
    ADMINISTRADOR_NO_ENCONTRADO(NOT_FOUND, "Administradora no encontrada."),
    SIN_PERMISO(FORBIDDEN, "Tu rol no permite esta acción."),
    ULTIMO_ADMINISTRADOR(CONFLICT, "Debe quedar al menos una administradora con rol de administración."),
    EMPLEADO_YA_VINCULADO(CONFLICT, "Ese empleado ya está vinculado a otra persona del panel."),
    VINCULO_PROPIO(CONFLICT, "No puedes quitar ni cambiar tu propio vínculo con un empleado: pídeselo a otra persona "
            + "con Administración."),
    OPERACION_SOBRE_SI_MISMA(CONFLICT, "No puedes cambiar tu propio rol ni darte de baja.");

    private final ErrorCategory category;
    private final String message;

    CoreError(ErrorCategory category, String message) {
        this.category = category;
        this.message = message;
    }

    @Override
    public ErrorCategory category() {
        return category;
    }

    @Override
    public String message() {
        return message;
    }
}
