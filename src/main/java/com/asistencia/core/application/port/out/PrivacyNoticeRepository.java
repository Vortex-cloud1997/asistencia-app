package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.PrivacyAck;
import com.asistencia.core.domain.model.PrivacyNotice;

import java.util.Optional;

/** Las versiones del aviso de privacidad de cada empresa y los «Entendido» de sus empleados. Todo se agrega. */
public interface PrivacyNoticeRepository {

    /** La última versión que publicó la empresa; vacío si nunca publicó (rige la plantilla base). */
    Optional<PrivacyNotice> ultima(Long companyId);

    Optional<PrivacyNotice> deLaEmpresa(Long companyId, Long noticeId);

    PrivacyNotice guardar(PrivacyNotice aviso);

    /** El último «Entendido» del empleado, de la versión que sea. */
    Optional<PrivacyAck> ultimoAcuse(Long companyId, Long employeeId);

    void guardarAcuse(PrivacyAck acuse);
}
