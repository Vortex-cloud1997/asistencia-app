package com.asistencia.core.application.service;

import com.asistencia.core.application.PrivacyNoticeProvider;
import com.asistencia.core.application.port.in.PurgePunchDataUseCase;
import com.asistencia.core.application.port.out.PunchRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Sin transacción propia a propósito: cada lote va en la suya (ver {@link PunchRepository#borrarFotosYUbicacion}),
 * así una empresa con miles de marcas vencidas no deja una transacción larga abierta.
 */
@ApplicationScoped
public class PurgePunchDataService implements PurgePunchDataUseCase {

    /** Marcas por transacción: pocas filas bloqueadas a la vez y por poco tiempo. */
    static final int LOTE = 500;

    private final PunchRepository marcaciones;
    private final PrivacyNoticeProvider avisos;
    private final Clock reloj;

    public PurgePunchDataService(PunchRepository marcaciones, PrivacyNoticeProvider avisos, Clock reloj) {
        this.marcaciones = marcaciones;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    @Override
    public List<CompanyPurge> borrarVencidos() {
        List<CompanyPurge> resultado = new ArrayList<>();
        for (Long companyId : marcaciones.empresasConDatosPorBorrar()) {
            resultado.add(borrarDe(companyId));
        }
        return resultado;
    }

    private CompanyPurge borrarDe(Long companyId) {
        int dias = 0;
        int total = 0;
        try {
            dias = avisos.vigente(companyId).diasConservacion();   // los que la empresa le prometió a su gente
            Instant ahora = reloj.instant();
            Instant antesDe = ahora.minus(Duration.ofDays(dias));
            int tocadas;
            do {
                tocadas = marcaciones.borrarFotosYUbicacion(companyId, antesDe, ahora, LOTE);
                total += tocadas;
            } while (tocadas == LOTE);
            return new CompanyPurge(companyId, dias, total, null);
        } catch (RuntimeException e) {
            // Lo ya borrado queda borrado (cada lote se confirmó); lo que falta, en la próxima pasada
            return new CompanyPurge(companyId, dias, total, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
