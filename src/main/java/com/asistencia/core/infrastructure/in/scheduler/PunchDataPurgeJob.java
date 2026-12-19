package com.asistencia.core.infrastructure.in.scheduler;

import com.asistencia.core.application.port.in.PurgePunchDataUseCase;
import com.asistencia.core.application.port.in.PurgePunchDataUseCase.CompanyPurge;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;

import static io.quarkus.scheduler.Scheduled.ConcurrentExecution.SKIP;

/**
 * Todas las madrugadas (por defecto 02:00 hora de Ecuador, cuando casi nadie marca) borra la foto y la ubicación de
 * las marcas que pasaron los días del aviso de privacidad de su empresa. No va en la bitácora (no lo hace una
 * persona): queda en el log y en el sello de cada marca. Si el servidor estaba apagado a esa hora, la pasada
 * siguiente borra lo atrasado.
 */
@ApplicationScoped
public class PunchDataPurgeJob {

    private final PurgePunchDataUseCase borrado;

    public PunchDataPurgeJob(PurgePunchDataUseCase borrado) {
        this.borrado = borrado;
    }

    @Scheduled(identity = "borrado-fotos-y-ubicacion", cron = "${asistencia.privacidad.borrado-cron}",
            timeZone = "${asistencia.zona-horaria}", concurrentExecution = SKIP)
    void borrar() {
        int marcas = 0;
        for (CompanyPurge empresa : borrado.borrarVencidos()) {
            marcas += empresa.punches();
            if (empresa.error() != null) {
                Log.errorf("Privacidad: no se terminó de borrar en la empresa %d (%d marcas borradas; se reintenta "
                        + "en la próxima pasada): %s", empresa.companyId(), empresa.punches(), empresa.error());
            } else if (empresa.punches() > 0) {
                Log.infof("Privacidad: empresa %d, %d marcas sin foto ni ubicación (más de %d días)",
                        empresa.companyId(), empresa.punches(), empresa.days());
            }
        }
        Log.infof("Privacidad: borrado diario terminado (%d marcas)", marcas);
    }
}
