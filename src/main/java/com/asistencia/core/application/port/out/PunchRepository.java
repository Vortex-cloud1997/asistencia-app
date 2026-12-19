package com.asistencia.core.application.port.out;

import com.asistencia.core.application.port.in.DailyReportUseCase.DailyRecord;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchCorrection;
import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PunchRepository {

    Punch guardar(Punch marcacion);

    /** Última marcación válida (no anulada) del empleado, de cualquier día. */
    Optional<LastPunch> ultimaDe(Long empleadoId);

    /** Las válidas (no anuladas), en orden. Sin los bytes de las fotos: solo si existen. */
    List<DailyRecord> registrosEntre(Long companyId, Instant desde, Instant hasta);

    /** Una marcación de la empresa, válida o anulada (para corregirla). */
    Optional<PunchRef> deLaEmpresa(Long companyId, Long marcacionId);

    /** Todas las del empleado en el rango, también las anuladas, con el motivo de su corrección, en orden. */
    List<CorrectablePunch> delEmpleadoEntre(Long empleadoId, Instant desde, Instant hasta);

    /**
     * Las marcas tal cual, una por una, en orden (para revisar reclamos o exportar). Sin coordenadas ni fotos.
     *
     * @param filtro empleado y sede opcionales (null = todos); las anuladas solo si se piden
     */
    List<RawPunch> crudasEntre(Long companyId, Instant desde, Instant hasta, RawFilter filtro);

    /**
     * La tacha: queda guardada, pero ya no cuenta.
     *
     * @return false si ya estaba anulada (no cambió nada)
     */
    boolean anular(Long marcacionId, Long correccionId);

    /** Lo justo para decidir si se puede anular. */
    record PunchRef(Long id, Long empleadoId, PunchType tipo, Instant fechaHora, boolean anulada) {
    }

    /**
     * Una marca vista para corregir.
     *
     * @param motivo         de la corrección que la creó (si es manual) o la anuló (si está anulada); null si no
     * @param autocorreccion esa corrección la hizo el mismo empleado
     */
    record CorrectablePunch(Long id, PunchType tipo, Instant fechaHora, PunchOrigin origen, boolean conFoto,
                            boolean anulada, PunchCorrection.Reason motivo, boolean autocorreccion) {
    }


    /** @param sedeId la sede donde se marcó */
    record RawFilter(Long empleadoId, Long sedeId, boolean incluirAnuladas) {
    }

    /**
     * Una marca cruda, sin coordenadas (LOPDP): solo la sede y si estaba fuera de zona.
     *
     * @param fueraDeZona solo en las del celular: lejos de la sede o sin ubicación
     * @param motivo      de la corrección que la creó (manual) o la anuló; null si no
     */
    record RawPunch(Long id, Long empleadoId, String codigo, String nombre, PunchType tipo, Instant fechaHora,
                    PunchOrigin origen, String sede, boolean otraSede, boolean teletrabajo, boolean fueraDeZona,
                    boolean conFoto, boolean anulada, PunchCorrection.Reason motivo, boolean autocorreccion,
                    boolean datosBorrados) {
    }

    /**
     * Empresas que tienen marcas con foto o ubicación todavía sin borrar (también las dadas de baja: sus datos
     * vencen igual).
     */
    List<Long> empresasConDatosPorBorrar();

    /**
     * Borra la foto y la ubicación (latitud, longitud, precisión y distancia) de hasta {@code lote} marcas de la
     * empresa hechas antes de {@code antesDe}, y les pone el sello {@code ahora}. Cada llamada va en su propia
     * transacción, corta, para no frenar a quien está marcando. Lo ya borrado no se vuelve a tocar: correrla dos
     * veces (o en dos réplicas a la vez) no hace daño.
     *
     * @return cuántas marcas tocó; menos que {@code lote} quiere decir que no quedan más
     */
    int borrarFotosYUbicacion(Long companyId, Instant antesDe, Instant ahora, int lote);

    /** La foto de una marcación, solo si pertenece a la empresa. */
    Optional<byte[]> fotoDe(Long marcacionId, Long companyId);
}
