package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.PrivacyNoticeRepository;
import com.asistencia.core.domain.model.PrivacyAck;
import com.asistencia.core.domain.model.PrivacyNotice;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class PrivacyNoticeRepositoryJpa implements PrivacyNoticeRepository, PanacheRepository<PrivacyNoticeEntity> {

    @Override
    public Optional<PrivacyNotice> ultima(Long companyId) {
        return find("companyId = ?1 order by version desc", companyId).firstResultOptional()
                .map(PrivacyNoticeRepositoryJpa::aDominio);
    }

    @Override
    public Optional<PrivacyNotice> deLaEmpresa(Long companyId, Long noticeId) {
        return find("id = ?1 and companyId = ?2", noticeId, companyId).firstResultOptional()
                .map(PrivacyNoticeRepositoryJpa::aDominio);
    }

    @Override
    public PrivacyNotice guardar(PrivacyNotice aviso) {
        if (aviso.id() != null) {
            throw new IllegalStateException("Una versión del aviso no se cambia: se publica la siguiente");
        }
        PrivacyNoticeEntity e = new PrivacyNoticeEntity();
        e.companyId = aviso.companyId();
        e.version = aviso.version();
        e.texto = aviso.texto();
        e.contacto = aviso.contacto();
        e.diasConservacion = aviso.diasConservacion();
        e.publicadoPor = aviso.publicadoPor();
        e.publicadoEn = aviso.publicadoEn();
        persist(e);
        return aDominio(e);
    }

    @Override
    public Optional<PrivacyAck> ultimoAcuse(Long companyId, Long employeeId) {
        return getEntityManager().createQuery("from PrivacyAckEntity where companyId = ?1 and employeeId = ?2 "
                        + "order by aceptadoEn desc, id desc", PrivacyAckEntity.class)
                .setParameter(1, companyId).setParameter(2, employeeId).setMaxResults(1)
                .getResultStream().findFirst()
                .map(a -> new PrivacyAck(a.id, a.companyId, a.employeeId, a.noticeId, a.versionBase, a.aceptadoEn));
    }

    @Override
    public void guardarAcuse(PrivacyAck acuse) {
        PrivacyAckEntity e = new PrivacyAckEntity();
        e.companyId = acuse.companyId();
        e.employeeId = acuse.employeeId();
        e.noticeId = acuse.noticeId();
        e.versionBase = acuse.versionBase();
        e.aceptadoEn = acuse.aceptadoEn();
        getEntityManager().persist(e);
    }

    private static PrivacyNotice aDominio(PrivacyNoticeEntity e) {
        return new PrivacyNotice(e.id, e.companyId, e.version, e.texto, e.contacto, e.diasConservacion,
                e.publicadoPor, e.publicadoEn);
    }
}
