package com.asistencia.core.infrastructure.out.persistence;

import com.asistencia.core.application.port.out.LoginFailureRepository;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Duration;
import java.time.Instant;

@ApplicationScoped
public class LoginFailureRepositoryJpa implements LoginFailureRepository, PanacheRepository<LoginFailureEntity> {

    private static final Duration RETENCION = Duration.ofDays(1);

    @Override
    public void record(String companyCode, String employeeCode, String ip, Instant at) {
        LoginFailureEntity entity = new LoginFailureEntity();
        entity.companyCode = acotar(companyCode, 30);
        entity.employeeCode = acotar(employeeCode, 254);
        entity.ip = acotar(ip, 45);
        entity.createdAt = at;
        persist(entity);
        delete("createdAt < ?1", at.minus(RETENCION));
    }

    @Override
    public long countForAccountSince(String companyCode, String employeeCode, Instant since) {
        return count("companyCode = ?1 and employeeCode = ?2 and createdAt >= ?3",
                acotar(companyCode, 30), acotar(employeeCode, 254), since);
    }

    @Override
    public long countForIpSince(String ip, Instant since) {
        return count("ip = ?1 and createdAt >= ?2", acotar(ip, 45), since);
    }

    @Override
    public void forgetAccountFailures(String companyCode, String employeeCode) {
        delete("companyCode = ?1 and employeeCode = ?2", acotar(companyCode, 30), acotar(employeeCode, 254));
    }

    /** Los valores vienen del cliente: nunca nulos ni más largos que la columna. */
    private static String acotar(String valor, int largo) {
        String texto = valor == null ? "" : valor.trim();
        return texto.length() > largo ? texto.substring(0, largo) : texto;
    }
}
