package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.AuditEntry.Actor;

import java.time.Instant;

/**
 * El aviso de privacidad. La ADMIN publica versiones nuevas (nunca cambia una publicada) y cada empleado toca
 * «Entendido» antes de su primera marca y cada vez que cambia la versión. Todo queda por empresa.
 */
public interface PrivacyNoticeUseCase {

    /** Lo que ve la ADMIN en Configuración → Privacidad. */
    NoticeSettings configuracion(Long companyId);

    /** Publica la versión siguiente y la deja en la bitácora. Sus empleados deberán volver a aceptar. */
    NoticeSettings publicar(Long companyId, PublishNotice nueva, Actor quien, String ip);

    /**
     * Cómo leería el empleado un borrador, sin guardar nada: el mismo relleno que usa la app, así el panel no tiene
     * una lógica propia. AVISO_NO_VALIDO si el borrador no se podría publicar.
     */
    String vistaPrevia(Long companyId, PublishNotice borrador);

    /** El aviso rellenado con los datos de su empresa y si ya lo aceptó. */
    EmployeeNotice paraEmpleado(Long companyId, Long employeeId);

    /** @param version la que leyó (clave como "base-1"); si ya no es la vigente, AVISO_CAMBIO (409) */
    EmployeeNotice aceptar(Long companyId, Long employeeId, String version);

    /** Para la ficha del empleado en el panel. */
    AckStatus estadoDe(Long companyId, Long employeeId);

    /**
     * @param currentVersion la clave que veía la ADMIN; si otra persona publicó antes, AVISO_CAMBIO (409)
     * @param contact        vacío = «Recursos Humanos de la empresa»
     */
    record PublishNotice(String text, String contact, Integer retentionDays, String currentVersion) {
    }

    /**
     * @param text      con marcadores {empresa}, {contacto} y {dias}, para editar
     * @param preview   el mismo texto rellenado, como lo leerá el empleado
     * @param byDefault true mientras la empresa use la plantilla base
     * @param publishedAt null si rige la base
     */
    record NoticeSettings(String version, int number, boolean byDefault, String text, String contact,
                          int retentionDays, String preview, Instant publishedAt, String defaultContact) {
    }

    record EmployeeNotice(String version, String text, boolean accepted, Instant acceptedAt) {
    }

    /**
     * @param acceptedVersion la que aceptó por última vez ("base-1", "empresa-3"), o null si nunca
     * @param upToDate        true si esa es la vigente (puede marcar)
     */
    record AckStatus(String acceptedVersion, Instant acceptedAt, boolean upToDate, String currentVersion) {
    }
}
