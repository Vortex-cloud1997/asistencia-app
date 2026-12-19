package com.asistencia.core.application.service;

import com.asistencia.core.application.PrivacyNoticeProvider;
import com.asistencia.core.application.port.in.PrivacyNoticeUseCase;
import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.PrivacyNoticeRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.ActivePrivacyNotice;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.CoreAuditAction;
import com.asistencia.core.domain.model.PrivacyAck;
import com.asistencia.core.domain.model.PrivacyNotice;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class PrivacyNoticeService implements PrivacyNoticeUseCase {

    private final PrivacyNoticeProvider vigentes;
    private final PrivacyNoticeRepository avisos;
    private final CompanyRepository empresas;
    private final EmployeeRepository empleados;
    private final AuditLog auditoria;
    private final Clock reloj;

    public PrivacyNoticeService(PrivacyNoticeProvider vigentes, PrivacyNoticeRepository avisos,
                                CompanyRepository empresas, EmployeeRepository empleados, AuditLog auditoria,
                                Clock reloj) {
        this.empleados = empleados;
        this.vigentes = vigentes;
        this.avisos = avisos;
        this.empresas = empresas;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    public NoticeSettings configuracion(Long companyId) {
        return vista(companyId, vigentes.vigente(companyId));
    }

    @Override
    @Transactional
    public NoticeSettings publicar(Long companyId, PublishNotice nueva, Actor quien, String ip) {
        empresas.lock(companyId);   // dos publicaciones a la vez van en fila: no chocan por el número de versión
        ActivePrivacyNotice antes = vigentes.vigente(companyId);
        if (nueva.currentVersion() == null || !nueva.currentVersion().equals(antes.clave())) {
            throw new DomainException(CoreError.AVISO_CAMBIO);
        }
        if (nueva.retentionDays() == null) {
            throw new DomainException(CoreError.AVISO_NO_VALIDO);
        }
        int versionAnterior = avisos.ultima(companyId).map(PrivacyNotice::version).orElse(0);
        PrivacyNotice publicado = avisos.guardar(PrivacyNotice.publicar(companyId, versionAnterior, nueva.text(),
                nueva.contact(), nueva.retentionDays(), quien.id(), reloj.instant()));
        ActivePrivacyNotice despues = ActivePrivacyNotice.de(publicado);

        Map<String, AuditEntry.Change> cambios = new LinkedHashMap<>();
        cambios.put("version", new AuditEntry.Change(antes.clave(), despues.clave()));
        if (antes.diasConservacion() != despues.diasConservacion()) {
            cambios.put("retentionDays", new AuditEntry.Change(antes.diasConservacion(), despues.diasConservacion()));
        }
        if (!Objects.equals(antes.contacto(), despues.contacto())) {
            cambios.put("contact", new AuditEntry.Change(antes.contacto(), despues.contacto()));
        }
        auditoria.registrar(AuditEntry.nueva(companyId, quien, CoreAuditAction.PRIVACY_NOTICE_PUBLISHED, companyId,
                null, cambios, ip, reloj.instant()));
        return vista(companyId, despues);
    }

    @Override
    public String vistaPrevia(Long companyId, PublishNotice borrador) {
        if (borrador.retentionDays() == null) {
            throw new DomainException(CoreError.AVISO_NO_VALIDO);
        }
        PrivacyNotice validado = PrivacyNotice.publicar(companyId, 0, borrador.text(), borrador.contact(),
                borrador.retentionDays(), null, reloj.instant());   // valida igual que al publicar
        return ActivePrivacyNotice.de(validado).rellenar(nombre(companyId));
    }

    @Override
    public EmployeeNotice paraEmpleado(Long companyId, Long employeeId) {
        ActivePrivacyNotice aviso = vigentes.vigente(companyId);
        Optional<PrivacyAck> acuse = avisos.ultimoAcuse(companyId, employeeId);
        boolean aceptado = aviso.cubiertoPor(acuse.orElse(null));
        return new EmployeeNotice(aviso.clave(), aviso.rellenar(nombre(companyId)), aceptado,
                aceptado ? acuse.get().aceptadoEn() : null);
    }

    @Override
    @Transactional
    public EmployeeNotice aceptar(Long companyId, Long employeeId, String version) {
        ActivePrivacyNotice aviso = vigentes.vigente(companyId);
        if (version == null || !version.equals(aviso.clave())) {
            throw new DomainException(CoreError.AVISO_CAMBIO);   // leyó otra versión: que lea la vigente
        }
        if (!aviso.cubiertoPor(avisos.ultimoAcuse(companyId, employeeId).orElse(null))) {
            avisos.guardarAcuse(PrivacyAck.de(companyId, employeeId, aviso, reloj.instant()));
        }
        return paraEmpleado(companyId, employeeId);
    }

    @Override
    public AckStatus estadoDe(Long companyId, Long employeeId) {
        empleados.porId(employeeId).filter(e -> e.companyId().equals(companyId))   // de otra empresa: no existe
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_NO_ENCONTRADO));
        ActivePrivacyNotice aviso = vigentes.vigente(companyId);
        Optional<PrivacyAck> acuse = avisos.ultimoAcuse(companyId, employeeId);
        if (acuse.isEmpty()) {
            return new AckStatus(null, null, false, aviso.clave());
        }
        PrivacyAck a = acuse.get();
        String aceptada = a.noticeId() == null
                ? ActivePrivacyNotice.claveDeBase(a.versionBase())
                : avisos.deLaEmpresa(companyId, a.noticeId()).map(ActivePrivacyNotice::de)
                        .map(ActivePrivacyNotice::clave).orElse(null);
        return new AckStatus(aceptada, a.aceptadoEn(), aviso.cubiertoPor(a), aviso.clave());
    }

    private NoticeSettings vista(Long companyId, ActivePrivacyNotice aviso) {
        String empresa = nombre(companyId);
        Instant publicado = aviso.esBase() ? null
                : avisos.deLaEmpresa(companyId, aviso.noticeId()).map(PrivacyNotice::publicadoEn).orElse(null);
        return new NoticeSettings(aviso.clave(), aviso.version(), aviso.esBase(), aviso.texto(), aviso.contacto(),
                aviso.diasConservacion(), aviso.rellenar(empresa), publicado,
                ActivePrivacyNotice.base(aviso.diasConservacion()).contactoPara(empresa));
    }

    private String nombre(Long companyId) {
        return empresas.byId(companyId).map(Company::name).orElseThrow();
    }
}
