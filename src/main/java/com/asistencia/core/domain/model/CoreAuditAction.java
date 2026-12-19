package com.asistencia.core.domain.model;

/** Las acciones del núcleo que quedan en la bitácora. Los nombres ya guardados no se cambian nunca. */
public enum CoreAuditAction implements AuditAction {

    // Empresa
    COMPANY_CREATED(Entidad.COMPANY),
    COMPANY_RULES_UPDATED(Entidad.COMPANY),
    PRIVACY_NOTICE_PUBLISHED(Entidad.COMPANY),
    SCHEDULE_SAVED(Entidad.SCHEDULE),
    SCHEDULE_CANCELLED(Entidad.SCHEDULE),

    // Sedes
    SITE_CREATED(Entidad.SITE),
    SITE_UPDATED(Entidad.SITE),
    SITE_DEACTIVATED(Entidad.SITE),
    SITE_REACTIVATED(Entidad.SITE),

    // Empleados
    EMPLOYEE_CREATED(Entidad.EMPLOYEE),
    EMPLOYEE_PIN_RESET(Entidad.EMPLOYEE),
    EMPLOYEE_DEACTIVATED(Entidad.EMPLOYEE),
    EMPLOYEE_REACTIVATED(Entidad.EMPLOYEE),
    EMPLOYMENT_PERIOD_CORRECTED(Entidad.EMPLOYEE),
    EMPLOYEE_SITE_CHANGED(Entidad.EMPLOYEE),
    EMPLOYEE_PUNCH_MODE_CHANGED(Entidad.EMPLOYEE),
    EMPLOYEE_ATTENDANCE_CONTROL_CHANGED(Entidad.EMPLOYEE),

    // Teletrabajo
    REMOTE_WORK_ADDED(Entidad.REMOTE_WORK),
    REMOTE_WORK_REMOVED(Entidad.REMOTE_WORK),

    // Permisos (justificaciones)
    LEAVE_CREATED(Entidad.LEAVE),
    LEAVE_CANCELLED(Entidad.LEAVE),

    // Feriados
    HOLIDAY_ADDED(Entidad.HOLIDAY),
    HOLIDAY_UPDATED(Entidad.HOLIDAY),
    HOLIDAY_REMOVED(Entidad.HOLIDAY),
    HOLIDAYS_IMPORTED(Entidad.COMPANY),
    /** Global: el operador reemplazó la plantilla de un año (sin empresa). */
    HOLIDAY_TEMPLATE_REPLACED(Entidad.HOLIDAY_TEMPLATE),

    // Accesos al panel
    ADMINISTRATOR_CREATED(Entidad.ADMINISTRATOR),
    ADMINISTRATOR_ROLE_CHANGED(Entidad.ADMINISTRATOR),
    ADMINISTRATOR_DEACTIVATED(Entidad.ADMINISTRATOR),
    ADMINISTRATOR_ACCESS_LINK_ISSUED(Entidad.ADMINISTRATOR),
    /** Indicó qué empleado es esta misma persona (o lo quitó): decide la regla de autocorrección. */
    ADMINISTRATOR_EMPLOYEE_LINKED(Entidad.ADMINISTRATOR),

    // Corrección de marcaciones
    PUNCH_ADDED_MANUAL(Entidad.PUNCH),
    PUNCH_ANNULLED(Entidad.PUNCH);

    private final String entidad;

    CoreAuditAction(String entidad) {
        this.entidad = entidad;
    }

    @Override
    public String entidad() {
        return entidad;
    }

    /** Los tipos de cosa del núcleo sobre los que se actúa. */
    public static final class Entidad {
        public static final String COMPANY = "COMPANY";
        public static final String SCHEDULE = "SCHEDULE";
        public static final String SITE = "SITE";
        public static final String EMPLOYEE = "EMPLOYEE";
        public static final String REMOTE_WORK = "REMOTE_WORK";
        public static final String ADMINISTRATOR = "ADMINISTRATOR";
        public static final String HOLIDAY = "HOLIDAY";
        public static final String LEAVE = "LEAVE";
        public static final String PUNCH = "PUNCH";
        public static final String HOLIDAY_TEMPLATE = "HOLIDAY_TEMPLATE";

        private Entidad() {
        }
    }
}
