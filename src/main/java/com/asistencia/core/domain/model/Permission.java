package com.asistencia.core.domain.model;

/**
 * Lo que una administradora puede hacer en el panel. Cada endpoint pide un permiso, no un rol:
 * si cambia lo que puede un rol, solo cambia {@link Administrator.Role}.
 */
public enum Permission {
    /** Ver la asistencia del día. */
    REPORT_READ,
    /** Ver las fotos de las marcaciones. */
    PHOTO_READ,
    /** Ver la lista de empleados. */
    EMPLOYEE_READ,
    /** Restablecer el PIN de un empleado (genera uno temporal y cierra su sesión). */
    PIN_RESET,
    /** Liberar el celular registrado de un empleado (modo escritorio) para que registre otro. */
    DEVICE_RELEASE,
    /** Corregir marcaciones (agregar una manual o anular una): solo el rol ADMIN; nunca la propia si hay otra ADMIN. */
    PUNCH_CORRECT,
    /** Registrar y anular permisos (vacaciones, permiso médico…): decisión de RR. HH., solo el rol ADMIN. */
    LEAVE_MANAGE,
    /** Registrar y quitar períodos de teletrabajo (decisión de RR. HH.: solo el rol ADMIN). */
    REMOTE_WORK_MANAGE,
    /** Dar de alta, de baja y reactivar empleados. */
    EMPLOYEE_WRITE,
    /** Crear administradoras, cambiar su rol, darlas de baja y enviarles enlaces. */
    ADMIN_MANAGE,
    /** Ver el historial de cambios de la empresa (la bitácora de auditoría). Todos los roles lo tienen. */
    AUDIT_READ,
    /** Configurar la empresa: cómo marca, sus sedes y sus reglas (intervalo, jornada, fuera de zona, red). */
    COMPANY_SETTINGS
}
